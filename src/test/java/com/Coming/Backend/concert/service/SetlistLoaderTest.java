package com.Coming.Backend.concert.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.Coming.Backend.common.exception.ErrorCode;
import com.Coming.Backend.concert.client.SetlistFmClient;
import com.Coming.Backend.concert.dto.SetlistResponse;
import com.Coming.Backend.concert.dto.SetlistTrackDto;
import com.Coming.Backend.concert.exception.SetlistUnavailableException;
import com.Coming.Backend.concert.repository.SetlistCacheRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SetlistLoaderTest {

    @InjectMocks
    private SetlistLoader setlistLoader;

    @Mock
    private SetlistCacheRepository setlistCacheRepository;

    @Mock
    private SetlistFmClient setlistFmClient;

    private static final String SETLIST_FM_ID = "63de4613";

    @BeforeEach
    void setUp() {
        lenient().when(setlistCacheRepository.find(any())).thenReturn(Optional.empty());
    }

    private static SetlistResponse buildTracks(int count) {
        return new SetlistResponse(
                IntStream.rangeClosed(1, count).mapToObj(i -> new SetlistTrackDto(i, "곡 " + i)).toList(),
                "https://www.setlist.fm/setlist/" + count);
    }

    /** 공연 ID from..to의 후보. setlist.fm ID는 "fm-{공연 ID}". */
    private static Map<Long, String> candidates(int from, int to) {
        Map<Long, String> setlistFmIds = new LinkedHashMap<>();
        LongStream.rangeClosed(from, to).forEach(id -> setlistFmIds.put(id, "fm-" + id));
        return setlistFmIds;
    }

    private static long elapsedMillis(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }

    // -------------------------------------------------------------------------
    // load
    // -------------------------------------------------------------------------

    @Test
    void should_return_cached_setlist_without_calling_setlist_fm_when_cache_hit() {
        // given
        given(setlistCacheRepository.find(SETLIST_FM_ID)).willReturn(Optional.of(buildTracks(2)));

        // when
        SetlistResponse result = setlistLoader.load(SETLIST_FM_ID);

        // then
        assertThat(result).isEqualTo(buildTracks(2));
        verifyNoInteractions(setlistFmClient);
    }

    @Test
    void should_return_fetched_setlist_and_save_to_cache_when_cache_miss() {
        // given
        given(setlistFmClient.getSetlist(SETLIST_FM_ID)).willReturn(Optional.of(buildTracks(2)));

        // when
        SetlistResponse result = setlistLoader.load(SETLIST_FM_ID);

        // then
        assertThat(result).isEqualTo(buildTracks(2));
        verify(setlistCacheRepository).save(SETLIST_FM_ID, buildTracks(2));
    }

    @Test
    void should_return_and_cache_empty_setlist_when_setlist_deleted_on_setlist_fm() {
        // given
        given(setlistFmClient.getSetlist(SETLIST_FM_ID)).willReturn(Optional.empty());

        // when
        SetlistResponse result = setlistLoader.load(SETLIST_FM_ID);

        // then
        assertThat(result.tracks()).isEmpty();
        assertThat(result.sourceUrl()).isNull();
        verify(setlistCacheRepository).save(SETLIST_FM_ID, result);
    }

    @Test
    void should_propagate_setlist_unavailable_without_caching_when_setlist_fm_fails() {
        // given
        given(setlistFmClient.getSetlist(SETLIST_FM_ID)).willThrow(new SetlistUnavailableException());

        // when & then
        assertThatThrownBy(() -> setlistLoader.load(SETLIST_FM_ID))
                .isInstanceOf(SetlistUnavailableException.class)
                .hasMessage(ErrorCode.SETLIST_TEMPORARILY_UNAVAILABLE.getMessage());
        verify(setlistCacheRepository, never()).save(any(), any());
    }

    // -------------------------------------------------------------------------
    // loadRecent
    // -------------------------------------------------------------------------

    @Test
    void should_fill_from_extra_candidates_when_some_setlists_are_empty() {
        // given
        given(setlistFmClient.getSetlist("fm-1")).willReturn(Optional.empty());
        given(setlistFmClient.getSetlist("fm-2")).willReturn(Optional.of(buildTracks(1)));
        given(setlistFmClient.getSetlist("fm-3")).willReturn(Optional.empty());
        given(setlistFmClient.getSetlist("fm-4")).willReturn(Optional.of(buildTracks(4)));

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 4), 2);

        // then
        assertThat(result).isEqualTo(Map.of(2L, buildTracks(1), 4L, buildTracks(4)));
        verify(setlistCacheRepository).save("fm-2", buildTracks(1));
    }

    @Test
    void should_return_empty_without_caching_when_all_setlists_failed() {
        // given
        given(setlistFmClient.getSetlist(any())).willThrow(new SetlistUnavailableException());

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 5), 3);

        // then
        assertThat(result).isEmpty();
        verify(setlistCacheRepository, never()).save(any(), any());
    }

    @Test
    void should_return_cached_setlists_at_deadline_when_setlist_fm_hangs() {
        // given
        given(setlistCacheRepository.find("fm-12")).willReturn(Optional.of(buildTracks(3)));
        CountDownLatch release = new CountDownLatch(1);
        given(setlistFmClient.getSetlist(any())).willAnswer(invocation -> {
            release.await();
            return Optional.of(buildTracks(3));
        });

        // when
        long start = System.nanoTime();
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 12), 10);

        // then
        assertThat(elapsedMillis(start)).isBetween(3_900L, 5_000L);
        assertThat(result).containsOnlyKeys(12L);
        release.countDown();
        // 시작한 2건은 끝나서 캐시에 남고, 대기하던 조회는 취소돼 호출되지 않는다
        verify(setlistCacheRepository, timeout(2_000).times(2)).save(any(), any());
        verify(setlistFmClient, times(2)).getSetlist(any());
    }

    @Test
    void should_call_only_two_and_skip_rest_when_setlist_fm_times_out() {
        // given: 실제 클라이언트처럼 3초 뒤에 실패한다
        given(setlistCacheRepository.find("fm-12")).willReturn(Optional.of(buildTracks(3)));
        given(setlistFmClient.getSetlist(any())).willAnswer(invocation -> {
            Thread.sleep(3_000);
            throw new SetlistUnavailableException();
        });

        // when
        long start = System.nanoTime();
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 12), 10);

        // then: 먼저 시작한 2건이 실패하면 대기하던 조회는 호출하지 않아 마감(4초) 전에 끝난다
        assertThat(elapsedMillis(start)).isBetween(2_900L, 3_900L);
        assertThat(result).containsOnlyKeys(12L);
        verify(setlistFmClient, times(2)).getSetlist(any());
    }

    @Test
    void should_return_only_cached_without_new_calls_when_recently_failed() {
        // given
        given(setlistFmClient.getSetlist("fm-1")).willThrow(new SetlistUnavailableException());
        setlistLoader.loadRecent(candidates(1, 1), 1);
        given(setlistCacheRepository.find("fm-3")).willReturn(Optional.of(buildTracks(3)));

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(2, 4), 3);

        // then
        assertThat(result).containsOnlyKeys(3L);
        verify(setlistFmClient, times(1)).getSetlist(any());
        verify(setlistCacheRepository, never()).save(any(), any());
    }

    @Test
    void should_call_setlist_fm_again_when_block_expired() {
        // given
        given(setlistFmClient.getSetlist("fm-1")).willThrow(new SetlistUnavailableException());
        given(setlistFmClient.getSetlist("fm-2")).willReturn(Optional.of(buildTracks(2)));
        long before = System.nanoTime();
        setlistLoader.loadRecent(candidates(1, 1), 1);
        long blockedUntil = (long) ReflectionTestUtils.getField(setlistLoader, "recentBlockedUntil");
        assertThat(blockedUntil - before).isBetween(30_000_000_000L, 31_000_000_000L);
        ReflectionTestUtils.setField(setlistLoader, "recentBlockedUntil", System.nanoTime());

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(2, 2), 1);

        // then
        assertThat(result).containsOnlyKeys(2L);
    }

    @Test
    void should_try_other_candidates_first_when_earlier_ones_keep_failing_after_block_expired() throws InterruptedException {
        // given: fm-1, fm-2는 계속 실패한다. 둘이 함께 시작한 뒤 실패해야 둘 다 실패로 기록된다
        CountDownLatch bothStarted = new CountDownLatch(2);
        given(setlistFmClient.getSetlist(any())).willAnswer(invocation -> {
            bothStarted.countDown();
            bothStarted.await(2, TimeUnit.SECONDS);
            throw new SetlistUnavailableException();
        });
        assertThat(setlistLoader.loadRecent(candidates(1, 5), 3)).isEmpty();
        ReflectionTestUtils.setField(setlistLoader, "recentBlockedUntil", System.nanoTime());
        // 이미 any()로 예외를 던지는 스텁이 있어 given(...)으로 덮을 수 없다
        for (int id = 3; id <= 5; id++) {
            willReturn(Optional.of(buildTracks(id))).given(setlistFmClient).getSetlist("fm-" + id);
        }

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 5), 3);

        // then: 결과 순서는 후보 순서 그대로다
        assertThat(result.keySet()).containsExactly(3L, 4L, 5L);
    }

    @Test
    void should_return_cache_filled_by_other_request_when_blocked_while_waiting() {
        // given: fm-1, fm-2가 두 스레드를 차지한 채 실패해 차단이 걸리는 동안, 대기하던 fm-3은 다른 요청이 캐시를 채웠다
        CountDownLatch bothStarted = new CountDownLatch(2);
        given(setlistFmClient.getSetlist(any())).willAnswer(invocation -> {
            bothStarted.countDown();
            bothStarted.await(2, TimeUnit.SECONDS);
            throw new SetlistUnavailableException();
        });
        given(setlistCacheRepository.find("fm-3")).willReturn(Optional.empty(), Optional.of(buildTracks(3)));

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 3), 3);

        // then
        assertThat(result).isEqualTo(Map.of(3L, buildTracks(3)));
        verify(setlistFmClient, times(2)).getSetlist(any());
    }

    @Test
    void should_not_block_new_calls_when_setlist_deleted_on_setlist_fm() {
        // given
        given(setlistFmClient.getSetlist("fm-1")).willReturn(Optional.empty());
        given(setlistFmClient.getSetlist("fm-2")).willReturn(Optional.of(buildTracks(2)));
        setlistLoader.loadRecent(candidates(1, 1), 1);

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(2, 2), 1);

        // then
        assertThat(result).containsOnlyKeys(2L);
    }

    @Test
    void should_still_call_setlist_fm_on_load_when_recent_is_blocked() {
        // given
        given(setlistFmClient.getSetlist("fm-1")).willThrow(new SetlistUnavailableException());
        given(setlistFmClient.getSetlist(SETLIST_FM_ID)).willReturn(Optional.of(buildTracks(2)));
        setlistLoader.loadRecent(candidates(1, 1), 1);

        // when & then
        assertThat(setlistLoader.load(SETLIST_FM_ID)).isEqualTo(buildTracks(2));
    }

    @Test
    void should_share_two_concurrent_calls_when_two_requests_arrive_together() {
        // given
        AtomicInteger running = new AtomicInteger();
        AtomicInteger maxRunning = new AtomicInteger();
        given(setlistFmClient.getSetlist(any())).willAnswer(invocation -> {
            maxRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
            Thread.sleep(100);
            running.decrementAndGet();
            return Optional.of(buildTracks(1));
        });

        // when
        CompletableFuture<Map<Long, SetlistResponse>> first =
                CompletableFuture.supplyAsync(() -> setlistLoader.loadRecent(candidates(1, 5), 5));
        CompletableFuture<Map<Long, SetlistResponse>> second =
                CompletableFuture.supplyAsync(() -> setlistLoader.loadRecent(candidates(6, 10), 5));

        // then
        assertThat(first.join()).hasSize(5);
        assertThat(second.join()).hasSize(5);
        assertThat(maxRunning).hasValue(2);
    }

    @Test
    void should_not_fetch_extra_candidates_when_cache_already_fills_size() {
        // given: 앞 순서의 fm-1은 필요하지만 fm-3까지 캐시로 2건이 차서 fm-4는 필요 없다
        given(setlistCacheRepository.find("fm-2")).willReturn(Optional.of(buildTracks(2)));
        given(setlistCacheRepository.find("fm-3")).willReturn(Optional.of(buildTracks(3)));
        given(setlistFmClient.getSetlist("fm-1")).willReturn(Optional.of(buildTracks(1)));

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 4), 2);

        // then
        assertThat(result).containsOnlyKeys(1L, 2L);
        verify(setlistCacheRepository, never()).find("fm-4");
        verify(setlistFmClient, never()).getSetlist("fm-4");
    }

    @Test
    void should_continue_to_older_candidates_and_stop_when_size_is_filled() {
        // given: 운영 사례처럼 4, 7, 8번째에만 곡이 있다
        given(setlistFmClient.getSetlist(any())).willAnswer(invocation -> {
            String id = invocation.getArgument(0);
            return Set.of("fm-4", "fm-7", "fm-8").contains(id) ? Optional.of(buildTracks(1)) : Optional.empty();
        });

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 20), 3);

        // then
        assertThat(result.keySet()).containsExactly(4L, 7L, 8L);
        verify(setlistFmClient, times(8)).getSetlist(any());
        verify(setlistFmClient, never()).getSetlist("fm-9");
    }

    @Test
    void should_call_only_size_candidates_when_first_ones_have_tracks() {
        // given
        given(setlistFmClient.getSetlist(any())).willReturn(Optional.of(buildTracks(1)));

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 20), 3);

        // then
        assertThat(result.keySet()).containsExactly(1L, 2L, 3L);
        verify(setlistFmClient, times(3)).getSetlist(any());
    }

    @Test
    void should_return_only_found_when_all_candidates_are_not_enough() {
        // given
        given(setlistFmClient.getSetlist(any())).willReturn(Optional.empty());
        willReturn(Optional.of(buildTracks(1))).given(setlistFmClient).getSetlist("fm-20");

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 20), 3);

        // then
        assertThat(result).containsOnlyKeys(20L);
        verify(setlistFmClient, times(20)).getSetlist(any());
    }

    @Test
    void should_apply_deadline_to_whole_request_when_candidates_are_loaded_in_sequence() {
        // given: 한 건에 1.5초씩 걸려 이어서 조회하면 4초 안에 다 볼 수 없다. fm-1만 곡이 있다
        given(setlistFmClient.getSetlist(any())).willAnswer(invocation -> {
            Thread.sleep(1_500);
            return "fm-1".equals(invocation.getArgument(0)) ? Optional.of(buildTracks(1)) : Optional.empty();
        });

        // when
        long start = System.nanoTime();
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 20), 3);

        // then
        assertThat(elapsedMillis(start)).isBetween(3_900L, 5_000L);
        assertThat(result).containsOnlyKeys(1L);
        // 마감 때 실행 중이던 2건까지만 호출하고, 끝까지 진행해 캐시를 채운다
        verify(setlistCacheRepository, timeout(2_000).times(6)).save(any(), any());
        verify(setlistFmClient, times(6)).getSetlist(any());
    }

    @Test
    void should_retry_recently_failed_newer_candidate_when_older_ones_fill_size() {
        // given: 한 번 실패한 최신 공연이 뒤 후보에 밀려 계속 빠지지 않아야 한다
        given(setlistFmClient.getSetlist("fm-1"))
                .willThrow(new SetlistUnavailableException())
                .willReturn(Optional.of(buildTracks(1)));
        setlistLoader.loadRecent(candidates(1, 1), 1);
        ReflectionTestUtils.setField(setlistLoader, "recentBlockedUntil", System.nanoTime());
        given(setlistFmClient.getSetlist("fm-2")).willReturn(Optional.of(buildTracks(2)));

        // when
        Map<Long, SetlistResponse> result = setlistLoader.loadRecent(candidates(1, 20), 1);

        // then
        assertThat(result).containsOnlyKeys(1L);
        verify(setlistFmClient, never()).getSetlist("fm-3");
    }

    @Test
    void should_interrupt_running_fetch_when_shut_down() throws InterruptedException {
        // given
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        given(setlistFmClient.getSetlist(any())).willAnswer(invocation -> {
            started.countDown();
            try {
                Thread.sleep(10_000);
            } catch (InterruptedException e) {
                interrupted.countDown();
            }
            throw new SetlistUnavailableException();
        });
        CompletableFuture.runAsync(() -> setlistLoader.loadRecent(candidates(1, 1), 1));
        assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();

        // when
        setlistLoader.shutdown();

        // then
        assertThat(interrupted.await(2, TimeUnit.SECONDS)).isTrue();
    }
}
