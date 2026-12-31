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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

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
     * 후보 순서대로 곡이 있는 셋리스트를 최대 size건 모은다. 조회에 실패했거나 제한 시간을 넘긴 후보는 뺀다.
     * setlist.fm 조회가 한 번 실패하면 30초 동안 새로 호출하지 않고 캐시에 있는 것만 모은다.
     *
     * @param setlistFmIds 공연 ID별 setlist.fm ID (후보 순서)
     * @return 공연 ID별 셋리스트
     */
    public Map<Long, SetlistResponse> loadRecent(Map<Long, String> setlistFmIds, int size) {
        long deadline = System.nanoTime() + RECENT_DEADLINE.toNanos();
        Map<Long, Future<SetlistResponse>> futures = submitLoads(setlistFmIds, size);
        Map<Long, SetlistResponse> setlists = new LinkedHashMap<>();
        try {
            for (Map.Entry<Long, Future<SetlistResponse>> entry : futures.entrySet()) {
                if (setlists.size() == size) {
                    break;
                }
                try {
                    SetlistResponse setlist = entry.getValue().get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
                    if (!setlist.tracks().isEmpty()) {
                        setlists.put(entry.getKey(), setlist);
                    }
                } catch (ExecutionException | TimeoutException e) {
                    log.warn("최근 셋리스트에서 제외 — concertId: {}, error: {}", entry.getKey(), e.toString());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            // 대기 중인 조회만 취소한다. 이미 시작한 조회는 끝까지 실행해 다음 요청이 쓸 캐시를 채운다
            futures.values().forEach(future -> future.cancel(false));
        }
        return setlists;
    }

    private Map<Long, Future<SetlistResponse>> submitLoads(Map<Long, String> setlistFmIds, int size) {
        Map<Long, Future<SetlistResponse>> futures = new LinkedHashMap<>();
        List<Map.Entry<String, FutureTask<SetlistResponse>>> tasks = new ArrayList<>();
        int cachedCount = 0;
        for (Map.Entry<Long, String> entry : setlistFmIds.entrySet()) {
            // 캐시만으로 size건이 차면 그 뒤 후보는 결과에 들어갈 수 없다
            if (cachedCount == size) {
                break;
            }
            String setlistFmId = entry.getValue();
            // 캐시에 있으면 다른 요청의 느린 조회 뒤에서 기다리지 않도록 바로 꺼낸다
            Optional<SetlistResponse> cached = setlistCacheRepository.find(setlistFmId);
            if (cached.isPresent()) {
                futures.put(entry.getKey(), CompletableFuture.completedFuture(cached.get()));
                if (!cached.get().tracks().isEmpty()) {
                    cachedCount++;
                }
            } else if (!isRecentBlocked()) {
                FutureTask<SetlistResponse> task = new FutureTask<>(() -> loadUnlessBlocked(setlistFmId));
                futures.put(entry.getKey(), task);
                tasks.add(Map.entry(setlistFmId, task));
            }
        }
        // 결과는 후보 순서로 모으되, 실패 기록이 있는 후보는 실행 대기열의 뒤로 보낸다
        tasks.stream()
                .sorted(Comparator.comparing(t -> recentFailedIds.contains(t.getKey())))
                .forEach(t -> recentExecutor.execute(t.getValue()));
        return futures;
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
