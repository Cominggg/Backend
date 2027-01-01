package com.Coming.Backend.concert.service;

import com.Coming.Backend.concert.client.SetlistFmClient;
import com.Coming.Backend.concert.dto.SetlistResponse;
import com.Coming.Backend.concert.exception.SetlistUnavailableException;
import com.Coming.Backend.concert.repository.SetlistCacheRepository;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 셋리스트를 캐시에서 찾고, 없으면 setlist.fm에서 조회해 캐시에 저장한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SetlistLoader {

    private static final SetlistResponse EMPTY_SETLIST = new SetlistResponse(List.of(), null);
    private static final int RECENT_CONCURRENCY = 2;
    private static final Duration RECENT_DEADLINE = Duration.ofSeconds(4);
    private static final Duration RECENT_BLOCK_AFTER_FAILURE = Duration.ofSeconds(30);
    private static final int MAX_FAILED_IDS = 1_000;

    private final SetlistCacheRepository setlistCacheRepository;
    private final SetlistFmClient setlistFmClient;

    // setlist.fm의 초당 호출 제한 때문에 요청마다가 아니라 서버 전체에서 동시 호출 수를 묶는다
    private final ExecutorService recentExecutor = Executors.newFixedThreadPool(
            RECENT_CONCURRENCY, Thread.ofPlatform().daemon().name("recent-setlist-", 0).factory());

    // shortcut: 서버 한 대 기준이라 메모리에만 둔다. 서버가 여러 대가 되면 Redis로 옮긴다
    private volatile long recentBlockedUntil = System.nanoTime();

    // 최근에 조회가 실패한 setlist.fm ID. 다음 조회에서 다른 후보보다 나중에 제출해 계속 실패하는 후보가 정상 후보를 막지 않게 한다
    private final Set<String> recentFailedIds = ConcurrentHashMap.newKeySet();

    @PreDestroy
    void shutdown() {
        recentExecutor.shutdownNow();
    }

    /**
     * setlist.fm에서 삭제된 셋리스트이면 빈 tracks를 반환하고, 그 결과도 캐시한다.
     *
     * @throws SetlistUnavailableException 캐시가 없고 setlist.fm 조회에 실패한 경우
     */
    public SetlistResponse load(String setlistFmId) {
        return setlistCacheRepository.find(setlistFmId).orElseGet(() -> fetch(setlistFmId));
    }

    private SetlistResponse fetch(String setlistFmId) {
        SetlistResponse fetched = setlistFmClient.getSetlist(setlistFmId).orElse(EMPTY_SETLIST);
        setlistCacheRepository.save(setlistFmId, fetched);
        return fetched;
    }

    /**
     * 곡이 있는 셋리스트를 최신 후보부터 최대 size건 모은다. 부족할 때만 다음 후보를 이어서 조회한다.
     * 조회에 실패했거나 제한 시간을 넘긴 후보는 뺀다.
     * setlist.fm 조회가 한 번 실패하면 30초 동안 새로 호출하지 않고 캐시에 있는 것만 모은다.
     *
     * @param setlistFmIds 공연 ID별 setlist.fm ID (후보 순서)
     * @return 공연 ID별 셋리스트 (후보 순서)
     */
    public Map<Long, SetlistResponse> loadRecent(Map<Long, String> setlistFmIds, int size) {
        long deadline = System.nanoTime() + RECENT_DEADLINE.toNanos();
        Map<Long, SetlistResponse> loaded = findCached(setlistFmIds, size);
        Map<Future<SetlistResponse>, Long> pending = new HashMap<>();
        CompletionService<SetlistResponse> completion = new ExecutorCompletionService<>(recentExecutor);
        try {
            while (true) {
                submitNeeded(setlistFmIds, size, loaded, pending, completion, false);
                if (pending.isEmpty()) {
                    // 실패 기록이 있는 후보는 다른 후보의 조회가 모두 끝난 뒤에 시도한다
                    submitNeeded(setlistFmIds, size, loaded, pending, completion, true);
                }
                if (pending.isEmpty()) {
                    break;
                }
                Future<SetlistResponse> done = completion.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
                if (done == null) {
                    log.warn("최근 셋리스트 제한 시간 초과 — concertIds: {}", pending.values());
                    break;
                }
                Long concertId = pending.remove(done);
                try {
                    loaded.put(concertId, done.get());
                } catch (ExecutionException e) {
                    loaded.put(concertId, EMPTY_SETLIST);
                    log.warn("최근 셋리스트에서 제외 — concertId: {}, error: {}", concertId, e.toString());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            // 대기 중인 조회만 취소한다. 이미 시작한 조회는 끝까지 실행해 다음 요청이 쓸 캐시를 채운다
            pending.keySet().forEach(future -> future.cancel(false));
        }
        Map<Long, SetlistResponse> setlists = new LinkedHashMap<>();
        setlistFmIds.keySet().stream()
                .filter(concertId -> hasTracks(loaded.get(concertId)))
                .limit(size)
                .forEach(concertId -> setlists.put(concertId, loaded.get(concertId)));
        return setlists;
    }

    // 캐시에 있으면 다른 요청의 느린 조회 뒤에서 기다리지 않도록 먼저 꺼낸다
    private Map<Long, SetlistResponse> findCached(Map<Long, String> setlistFmIds, int size) {
        Map<Long, SetlistResponse> cached = new HashMap<>();
        int cachedCount = 0;
        for (Map.Entry<Long, String> entry : setlistFmIds.entrySet()) {
            // 캐시만으로 size건이 차면 그 뒤 후보는 결과에 들어갈 수 없다
            if (cachedCount == size) {
                break;
            }
            Optional<SetlistResponse> found = setlistCacheRepository.find(entry.getValue());
            if (found.isPresent()) {
                cached.put(entry.getKey(), found.get());
                if (hasTracks(found.get())) {
                    cachedCount++;
                }
            }
        }
        return cached;
    }

    /**
     * 앞 후보에 모두 곡이 있다고 봐도 size건 안에 드는 후보만 제출한다. 그래서 size건이 찬 뒤의 후보는 호출하지 않는다.
     */
    private void submitNeeded(Map<Long, String> setlistFmIds, int size, Map<Long, SetlistResponse> loaded,
                              Map<Future<SetlistResponse>, Long> pending,
                              CompletionService<SetlistResponse> completion, boolean includeFailed) {
        int count = 0;
        for (Map.Entry<Long, String> entry : setlistFmIds.entrySet()) {
            if (count == size || isRecentBlocked()) {
                return;
            }
            Long concertId = entry.getKey();
            String setlistFmId = entry.getValue();
            if (loaded.containsKey(concertId)) {
                if (hasTracks(loaded.get(concertId))) {
                    count++;
                }
            } else if (pending.containsValue(concertId)) {
                count++;
            } else if (includeFailed || !recentFailedIds.contains(setlistFmId)) {
                pending.put(completion.submit(() -> loadUnlessBlocked(setlistFmId)), concertId);
                count++;
            }
        }
    }

    private static boolean hasTracks(SetlistResponse setlist) {
        return setlist != null && !setlist.tracks().isEmpty();
    }

    private SetlistResponse loadUnlessBlocked(String setlistFmId) {
        // 대기하는 동안 다른 조회가 실패했을 수 있어 호출 직전에 다시 확인한다
        if (isRecentBlocked()) {
            return setlistCacheRepository.find(setlistFmId).orElse(EMPTY_SETLIST);
        }
        try {
            SetlistResponse setlist = load(setlistFmId);
            recentFailedIds.remove(setlistFmId);
            return setlist;
        } catch (SetlistUnavailableException e) {
            // shortcut: 상한에 닿으면 기록을 모두 비운다. 실패 ID가 1,000개를 넘는 장애는 순서 조정이 의미 없다
            if (recentFailedIds.size() >= MAX_FAILED_IDS) {
                recentFailedIds.clear();
            }
            recentFailedIds.add(setlistFmId);
            recentBlockedUntil = System.nanoTime() + RECENT_BLOCK_AFTER_FAILURE.toNanos();
            throw e;
        }
    }

    private boolean isRecentBlocked() {
        return recentBlockedUntil - System.nanoTime() > 0;
    }
}
