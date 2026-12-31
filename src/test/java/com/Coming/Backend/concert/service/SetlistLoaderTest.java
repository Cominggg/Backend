package com.Coming.Backend.concert.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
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
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
}
