package com.Coming.Backend.concert.service;

import com.Coming.Backend.concert.client.SetlistFmClient;
import com.Coming.Backend.concert.dto.SetlistResponse;
import com.Coming.Backend.concert.exception.SetlistUnavailableException;
import com.Coming.Backend.concert.repository.SetlistCacheRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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

    private final SetlistCacheRepository setlistCacheRepository;
    private final SetlistFmClient setlistFmClient;

    // setlist.fm의 초당 호출 제한 때문에 요청마다가 아니라 서버 전체에서 동시 호출 수를 묶는다
    private final ExecutorService recentExecutor = Executors.newFixedThreadPool(
            RECENT_CONCURRENCY, Thread.ofPlatform().daemon().name("recent-setlist-", 0).factory());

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
     *
     * @param setlistFmIds 공연 ID별 setlist.fm ID (후보 순서)
     * @return 공연 ID별 셋리스트
     */
    public Map<Long, SetlistResponse> loadRecent(Map<Long, String> setlistFmIds, int size) {
        long deadline = System.nanoTime() + RECENT_DEADLINE.toNanos();
        Map<Long, Future<SetlistResponse>> futures = submitLoads(setlistFmIds);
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

    private Map<Long, Future<SetlistResponse>> submitLoads(Map<Long, String> setlistFmIds) {
        Map<Long, Future<SetlistResponse>> futures = new LinkedHashMap<>();
        setlistFmIds.forEach((concertId, setlistFmId) ->
                // 캐시에 있으면 다른 요청의 느린 조회 뒤에서 기다리지 않도록 바로 꺼낸다
                futures.put(concertId, setlistCacheRepository.find(setlistFmId)
                        .<Future<SetlistResponse>>map(CompletableFuture::completedFuture)
                        .orElseGet(() -> recentExecutor.submit(() -> load(setlistFmId)))));
        return futures;
    }
}
