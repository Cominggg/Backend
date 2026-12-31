package com.Coming.Backend.concert.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.Coming.Backend.artist.entity.Artist;
import com.Coming.Backend.artist.entity.UserFollowArtist;
import com.Coming.Backend.artist.repository.ArtistAliasRepository;
import com.Coming.Backend.artist.repository.ArtistRepository;
import com.Coming.Backend.artist.repository.UserFollowArtistRepository;
import com.Coming.Backend.calendar.entity.UserConcertCalendar;
import com.Coming.Backend.calendar.repository.UserConcertCalendarRepository;
import com.Coming.Backend.common.exception.ErrorCode;
import com.Coming.Backend.common.response.PageResponse;
import com.Coming.Backend.concert.dto.ArtistSummary;
import com.Coming.Backend.concert.dto.ConcertDetailResponse;
import com.Coming.Backend.concert.dto.ConcertStatsResponse;
import com.Coming.Backend.concert.dto.ConcertSummaryResponse;
import com.Coming.Backend.concert.dto.RecentSetlistResponse;
import com.Coming.Backend.concert.dto.SetlistResponse;
import com.Coming.Backend.concert.entity.Setlist;
import com.Coming.Backend.concert.repository.SetlistRepository;
import com.Coming.Backend.concert.repository.SetlistCacheRepository;
import com.Coming.Backend.concert.client.SetlistFmClient;
import com.Coming.Backend.concert.dto.SetlistTrackDto;
import com.Coming.Backend.concert.exception.SetlistUnavailableException;
import com.Coming.Backend.concert.entity.Concert;
import com.Coming.Backend.concert.entity.ConcertArtist;
import com.Coming.Backend.concert.entity.ConcertBookingLink;
import com.Coming.Backend.concert.entity.ConcertStatus;
import com.Coming.Backend.concert.exception.ConcertNotFoundException;
import com.Coming.Backend.concert.repository.ConcertArtistRepository;
import com.Coming.Backend.concert.repository.ConcertBookingLinkRepository;
import com.Coming.Backend.concert.repository.ConcertRepository;
import com.Coming.Backend.rating.dto.RatingSummary;
import com.Coming.Backend.rating.entity.RatingTargetType;
import com.Coming.Backend.rating.service.RatingService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.PlatformTransactionManager;

@ExtendWith(MockitoExtension.class)
class ConcertServiceTest {

    @InjectMocks
    private ConcertService concertService;

    @Mock
    private ConcertRepository concertRepository;

    @Mock
    private ConcertArtistRepository concertArtistRepository;

    @Mock
    private ConcertBookingLinkRepository concertBookingLinkRepository;


    @Mock
    private ArtistRepository artistRepository;

    @Mock
    private ArtistAliasRepository artistAliasRepository;

    @Mock
    private UserConcertCalendarRepository userConcertCalendarRepository;

    @Mock
    private UserFollowArtistRepository userFollowArtistRepository;

    @Mock
    private SetlistRepository setlistRepository;

    @Mock
    private SetlistCacheRepository setlistCacheRepository;

    @Mock
    private SetlistFmClient setlistFmClient;

    @Mock
    private RatingService ratingService;

    @Mock
    private PlatformTransactionManager transactionManager;

    private static final Long CONCERT_ID = 1L;
    private static final Long ARTIST_ID = 10L;
    private static final Long USER_ID = 100L;
    private static final Pageable PAGEABLE = PageRequest.of(0, 20);
    private static final Pageable STABLE_PAGEABLE = PageRequest.of(0, 20, Sort.by("id"));

    @BeforeEach
    void setUp() {
        // 평점 집계는 대부분의 테스트와 무관하므로 기본값(빈 맵)을 lenient로 스텁한다.
        // 평점 매핑을 직접 검증하는 테스트는 개별적으로 given()을 재정의한다.
        lenient().when(ratingService.getSummaries(any(), any())).thenReturn(Map.of());
    }

    private Concert buildConcert(Long id, ConcertStatus status) {
        return Concert.builder()
                .id(id)
                .kopisId("kopis-" + id)
                .title("공연 " + id)
                .startDate(LocalDate.of(2025, 6, 1))
                .endDate(LocalDate.of(2025, 6, 3))
                .venueName("올림픽공원")
                .posterUrl("https://example.com/poster.jpg")
                .price("전석 99,000원")
                .status(status)
                .viewCount(0L)
                .kopisUpdateDate(LocalDate.now())
                .build();
    }

    private Artist buildArtist(Long id, String name) {
        return Artist.builder()
                .id(id)
                .mbid("mbid-" + id)
                .name(name)
                .isComing(true)
                .build();
    }

    private ConcertArtist buildConcertArtist(Long concertId, Long artistId) {
        return ConcertArtist.builder()
                .concertId(concertId)
                .artistId(artistId)
                .build();
    }

    // -------------------------------------------------------------------------
    // getPopularConcerts
    // -------------------------------------------------------------------------

    @Test
    void should_return_popular_concerts_with_artist_name_ordered_by_view_count() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        ConcertArtist concertArtist = buildConcertArtist(CONCERT_ID, ARTIST_ID);
        Artist artist = buildArtist(ARTIST_ID, "YOASOBI");

        given(concertRepository.findTop10Popular(anyList())).willReturn(List.of(concert));
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID)))
                .willReturn(List.of(concertArtist));
        given(artistRepository.findAllById(any())).willReturn(List.of(artist));

        // when
        List<ConcertSummaryResponse> result = concertService.getPopularConcerts(null);

        // then
        assertThat(result).hasSize(1);
        assertThat(result.get(0).artists()).containsExactly(new ArtistSummary(ARTIST_ID, "YOASOBI", null));
        verify(concertRepository).findTop10Popular(anyList());
    }

    @Test
    void should_return_empty_list_when_no_popular_concerts_exist() {
        // given
        given(concertRepository.findTop10Popular(anyList())).willReturn(List.of());

        // when
        List<ConcertSummaryResponse> result = concertService.getPopularConcerts(null);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    void should_return_is_in_calendar_false_for_popular_concerts_when_user_is_not_authenticated() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);

        given(concertRepository.findTop10Popular(anyList())).willReturn(List.of(concert));
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID)))
                .willReturn(List.of());

        // when
        List<ConcertSummaryResponse> result = concertService.getPopularConcerts(null);

        // then
        assertThat(result.get(0).isInCalendar()).isFalse();
    }

    @Test
    void should_return_is_in_calendar_true_for_popular_concerts_when_authenticated_user_has_concert_in_calendar() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        UserConcertCalendar calendarEntry = UserConcertCalendar.builder()
                .userId(USER_ID)
                .concertId(CONCERT_ID)
                .build();

        given(concertRepository.findTop10Popular(anyList())).willReturn(List.of(concert));
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID)))
                .willReturn(List.of());
        given(userConcertCalendarRepository.findByUserIdAndConcertIdIn(USER_ID, List.of(CONCERT_ID)))
                .willReturn(List.of(calendarEntry));

        // when
        List<ConcertSummaryResponse> result = concertService.getPopularConcerts(USER_ID);

        // then
        assertThat(result.get(0).isInCalendar()).isTrue();
    }

    @Test
    void should_map_rating_summary_per_concert_and_use_default_when_only_some_concerts_have_ratings() {
        // given
        Concert rated = buildConcert(1L, ConcertStatus.UPCOMING);
        Concert unrated = buildConcert(2L, ConcertStatus.UPCOMING);
        RatingSummary ratingSummary = new RatingSummary(4.0, 5L);

        given(concertRepository.findTop10Popular(anyList())).willReturn(List.of(rated, unrated));
        given(concertArtistRepository.findByConcertIdIn(List.of(1L, 2L))).willReturn(List.of());
        given(ratingService.getSummaries(RatingTargetType.CONCERT, List.of(1L, 2L)))
                .willReturn(Map.of(1L, ratingSummary));

        // when
        List<ConcertSummaryResponse> result = concertService.getPopularConcerts(null);

        // then
        assertThat(result.get(0).averageRating()).isEqualTo(4.0);
        assertThat(result.get(0).ratingCount()).isEqualTo(5L);
        assertThat(result.get(1).averageRating()).isNull();
        assertThat(result.get(1).ratingCount()).isZero();
    }

    @Test
    void should_query_only_upcoming_and_ongoing_when_getting_popular_concerts() {
        // given
        Concert upcomingConcert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findTop10Popular(List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING)))
                .willReturn(List.of(upcomingConcert));
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());

        // when
        List<ConcertSummaryResponse> result = concertService.getPopularConcerts(null);

        // then
        assertThat(result).hasSize(1);
        assertThat(result.get(0).status()).isEqualTo(ConcertStatus.UPCOMING);
    }

    // -------------------------------------------------------------------------
    // getConcertStats
    // -------------------------------------------------------------------------

    @Test
    void should_return_concert_count_when_concerts_exist_in_given_month() {
        // given
        given(concertRepository.countByYearAndMonth(2025, 8)).willReturn(12);

        // when
        ConcertStatsResponse result = concertService.getConcertStats(2025, 8);

        // then
        assertThat(result.concertCount()).isEqualTo(12);
        verify(concertRepository).countByYearAndMonth(2025, 8);
    }

    @Test
    void should_return_zero_when_no_concerts_exist_in_given_month() {
        // given
        given(concertRepository.countByYearAndMonth(2025, 1)).willReturn(0);

        // when
        ConcertStatsResponse result = concertService.getConcertStats(2025, 1);

        // then
        assertThat(result.concertCount()).isZero();
    }

    // -------------------------------------------------------------------------
    // getConcerts — 기본 조회 (q 없음 / q 있음 / status)
    // -------------------------------------------------------------------------

    @Test
    void should_call_find_concerts_when_q_is_not_given() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        Page<Concert> page = new PageImpl<>(List.of(concert), PAGEABLE, 1);
        ConcertArtist concertArtist = buildConcertArtist(CONCERT_ID, ARTIST_ID);
        Artist artist = buildArtist(ARTIST_ID, "YOASOBI");

        given(concertRepository.findConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(page);
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID)))
                .willReturn(List.of(concertArtist));
        given(artistRepository.findAllById(any())).willReturn(List.of(artist));

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, null, null, null, null, PAGEABLE, null);

        // then
        verify(concertRepository).findConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE));
        verify(concertRepository, never()).searchConcerts(any(), any(), any(), any(), anyBoolean(), any(), any(), any());
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).artists()).containsExactly(new ArtistSummary(ARTIST_ID, "YOASOBI", null));
    }

    @Test
    void should_escape_like_wildcards_when_q_contains_percent_and_underscore() {
        // given
        given(concertRepository.searchConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq("%50\\%\\_off%"), eq(STABLE_PAGEABLE)))
                .willReturn(Page.empty(PAGEABLE));

        // when
        concertService.getConcerts("50%_OFF", null, null, null, null, PAGEABLE, null);

        // then
        verify(concertRepository).searchConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq("%50\\%\\_off%"), eq(STABLE_PAGEABLE));
    }

    @Test
    void should_call_search_concerts_with_lowercased_wrapped_query_when_q_is_given() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        Page<Concert> page = new PageImpl<>(List.of(concert), PAGEABLE, 1);

        given(concertRepository.searchConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq("%iu%"), eq(STABLE_PAGEABLE)))
                .willReturn(page);
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts("IU", null, null, null, null, PAGEABLE, null);

        // then
        verify(concertRepository).searchConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq("%iu%"), eq(STABLE_PAGEABLE));
        verify(concertRepository, never()).findConcerts(any(), any(), any(), any(), anyBoolean(), any(), any());
        assertThat(response.content()).hasSize(1);
    }

    @Test
    void should_pass_status_filter_to_find_concerts_when_status_is_given() {
        // given
        Page<Concert> page = new PageImpl<>(List.of(), PAGEABLE, 0);
        given(concertRepository.findConcerts(anyList(), eq(List.of(ConcertStatus.UPCOMING)), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(page);

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, List.of(ConcertStatus.UPCOMING), null, null, null, PAGEABLE, null);

        // then
        verify(concertRepository).findConcerts(anyList(), eq(List.of(ConcertStatus.UPCOMING)), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE));
        assertThat(response.content()).isEmpty();
    }

    @Test
    void should_return_empty_page_when_no_concerts_match_filter() {
        // given
        Page<Concert> emptyPage = new PageImpl<>(List.of(), PAGEABLE, 0);
        given(concertRepository.findConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(emptyPage);

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, null, null, null, null, PAGEABLE, null);

        // then
        assertThat(response.content()).isEmpty();
        assertThat(response.totalElements()).isZero();
    }

    @Test
    void should_return_empty_page_when_status_is_excluded() {
        // given
        // EXCLUDED는 리포지토리 쿼리 내 status NOT IN :hidden 조건에 의해 항상 걸러진다
        Page<Concert> emptyPage = new PageImpl<>(List.of(), PAGEABLE, 0);
        given(concertRepository.findConcerts(anyList(), eq(List.of(ConcertStatus.EXCLUDED)), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(emptyPage);

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, List.of(ConcertStatus.EXCLUDED), null, null, null, PAGEABLE, null);

        // then
        assertThat(response.content()).isEmpty();
        assertThat(response.totalElements()).isZero();
        verify(concertRepository).findConcerts(anyList(), eq(List.of(ConcertStatus.EXCLUDED)), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE));
    }

    @Test
    void should_pass_all_statuses_to_find_concerts_when_multiple_statuses_given() {
        // given
        List<ConcertStatus> statuses = List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING);
        Page<Concert> page = new PageImpl<>(List.of(), PAGEABLE, 0);
        given(concertRepository.findConcerts(anyList(), eq(statuses), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(page);

        // when
        concertService.getConcerts(null, statuses, null, null, null, PAGEABLE, null);

        // then
        verify(concertRepository).findConcerts(anyList(), eq(statuses), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE));
    }

    @Test
    void should_pass_null_statuses_to_find_concerts_when_empty_status_list_given() {
        // given
        Page<Concert> page = new PageImpl<>(List.of(), PAGEABLE, 0);
        given(concertRepository.findConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(page);

        // when
        concertService.getConcerts(null, List.of(), null, null, null, PAGEABLE, null);

        // then
        verify(concertRepository).findConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE));
    }

    @Test
    void should_append_id_sort_after_requested_sort_when_find_concerts_called_with_start_date_sort() {
        // given
        Pageable requested = PageRequest.of(1, 10, Sort.by(Sort.Direction.ASC, "startDate"));
        Pageable expected = PageRequest.of(1, 10, Sort.by(Sort.Order.asc("startDate"), Sort.Order.asc("id")));
        Page<Concert> page = new PageImpl<>(List.of(), expected, 0);
        given(concertRepository.findConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(expected)))
                .willReturn(page);

        // when
        concertService.getConcerts(null, null, null, null, null, requested, null);

        // then
        verify(concertRepository).findConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(expected));
    }

    @Test
    void should_append_id_sort_after_requested_sort_when_search_concerts_called_with_start_date_sort() {
        // given
        Pageable requested = PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "startDate"));
        Pageable expected = PageRequest.of(0, 20, Sort.by(Sort.Order.asc("startDate"), Sort.Order.asc("id")));
        Page<Concert> page = new PageImpl<>(List.of(), expected, 0);
        given(concertRepository.searchConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq("%iu%"), eq(expected)))
                .willReturn(page);

        // when
        concertService.getConcerts("IU", null, null, null, null, requested, null);

        // then
        verify(concertRepository).searchConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq("%iu%"), eq(expected));
    }

    // -------------------------------------------------------------------------
    // getConcerts — inCalendar
    // -------------------------------------------------------------------------

    @Test
    void should_return_empty_page_when_in_calendar_true_and_user_not_authenticated() {
        // given
        // userId == null이면 레포를 호출하지 않고 즉시 빈 페이지를 반환한다

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, null, true, null, null, PAGEABLE, null);

        // then
        assertThat(response.content()).isEmpty();
        assertThat(response.totalElements()).isZero();
        verify(concertRepository, never()).findConcerts(any(), any(), any(), any(), anyBoolean(), any(), any());
        verify(concertRepository, never()).searchConcerts(any(), any(), any(), any(), anyBoolean(), any(), any(), any());
    }

    @Test
    void should_pass_authenticated_user_id_as_calendar_user_id_when_in_calendar_true() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        Page<Concert> page = new PageImpl<>(List.of(concert), PAGEABLE, 1);

        given(concertRepository.findConcerts(anyList(), isNull(), eq(USER_ID), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(page);
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());
        given(userConcertCalendarRepository.findByUserIdAndConcertIdIn(USER_ID, List.of(CONCERT_ID)))
                .willReturn(List.of());

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, null, true, null, null, PAGEABLE, USER_ID);

        // then
        verify(concertRepository).findConcerts(anyList(), isNull(), eq(USER_ID), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE));
        assertThat(response.content()).hasSize(1);
    }

    // -------------------------------------------------------------------------
    // getConcerts — followedOnly
    // -------------------------------------------------------------------------

    @Test
    void should_return_empty_page_when_followed_only_true_and_user_not_authenticated() {
        // given
        // userId == null이면 팔로우 목록 조회 없이 즉시 빈 페이지를 반환한다

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, null, null, true, null, PAGEABLE, null);

        // then
        assertThat(response.content()).isEmpty();
        verify(userFollowArtistRepository, never()).findByUserId(any());
        verify(concertRepository, never()).findConcerts(any(), any(), any(), any(), anyBoolean(), any(), any());
    }

    @Test
    void should_return_empty_page_when_followed_only_true_and_user_follows_no_artists() {
        // given
        given(userFollowArtistRepository.findByUserId(USER_ID)).willReturn(List.of());

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, null, null, true, null, PAGEABLE, USER_ID);

        // then
        assertThat(response.content()).isEmpty();
        verify(concertRepository, never()).findConcerts(any(), any(), any(), any(), anyBoolean(), any(), any());
    }

    @Test
    void should_pass_followed_artist_ids_when_followed_only_true_and_user_has_follows() {
        // given
        UserFollowArtist follow = UserFollowArtist.builder().userId(USER_ID).artistId(ARTIST_ID).build();
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        Page<Concert> page = new PageImpl<>(List.of(concert), PAGEABLE, 1);

        given(userFollowArtistRepository.findByUserId(USER_ID)).willReturn(List.of(follow));
        given(concertRepository.findConcerts(anyList(), isNull(), isNull(), eq(List.of(ARTIST_ID)), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(page);
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, null, null, true, null, PAGEABLE, USER_ID);

        // then
        verify(concertRepository).findConcerts(anyList(), isNull(), isNull(), eq(List.of(ARTIST_ID)), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE));
        assertThat(response.content()).hasSize(1);
    }

    // -------------------------------------------------------------------------
    // getConcerts — ticketOpenPending / 필터 조합
    // -------------------------------------------------------------------------

    @Test
    void should_pass_ticket_open_pending_true_to_repository_when_ticket_open_pending_given() {
        // given
        Page<Concert> page = new PageImpl<>(List.of(), PAGEABLE, 0);
        given(concertRepository.findConcerts(anyList(), isNull(), isNull(), isNull(), eq(true), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(page);

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, null, null, null, true, PAGEABLE, null);

        // then
        verify(concertRepository).findConcerts(anyList(), isNull(), isNull(), isNull(), eq(true), any(LocalDateTime.class), eq(STABLE_PAGEABLE));
        assertThat(response.content()).isEmpty();
    }

    @Test
    void should_combine_status_calendar_and_ticket_open_pending_filters_when_given_together() {
        // given
        Page<Concert> page = new PageImpl<>(List.of(), PAGEABLE, 0);
        given(concertRepository.findConcerts(anyList(), eq(List.of(ConcertStatus.UPCOMING)), eq(USER_ID), isNull(), eq(true), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(page);

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(
                null, List.of(ConcertStatus.UPCOMING), true, null, true, PAGEABLE, USER_ID);

        // then
        verify(concertRepository).findConcerts(anyList(), eq(List.of(ConcertStatus.UPCOMING)), eq(USER_ID), isNull(), eq(true), any(LocalDateTime.class), eq(STABLE_PAGEABLE));
        assertThat(response.content()).isEmpty();
    }

    // -------------------------------------------------------------------------
    // getConcerts — isInCalendar 매핑
    // -------------------------------------------------------------------------

    @Test
    void should_return_is_in_calendar_true_when_authenticated_user_has_concert_in_calendar() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        Page<Concert> page = new PageImpl<>(List.of(concert), PAGEABLE, 1);
        UserConcertCalendar calendarEntry = UserConcertCalendar.builder()
                .userId(USER_ID)
                .concertId(CONCERT_ID)
                .build();

        given(concertRepository.findConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(page);
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID)))
                .willReturn(List.of());
        given(userConcertCalendarRepository.findByUserIdAndConcertIdIn(USER_ID, List.of(CONCERT_ID)))
                .willReturn(List.of(calendarEntry));

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, null, null, null, null, PAGEABLE, USER_ID);

        // then
        assertThat(response.content().get(0).isInCalendar()).isTrue();
    }

    @Test
    void should_return_is_in_calendar_false_when_user_id_is_null_in_concert_list() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        Page<Concert> page = new PageImpl<>(List.of(concert), PAGEABLE, 1);

        given(concertRepository.findConcerts(anyList(), isNull(), isNull(), isNull(), eq(false), any(LocalDateTime.class), eq(STABLE_PAGEABLE)))
                .willReturn(page);
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID)))
                .willReturn(List.of());

        // when
        PageResponse<ConcertSummaryResponse> response = concertService.getConcerts(null, null, null, null, null, PAGEABLE, null);

        // then
        assertThat(response.content().get(0).isInCalendar()).isFalse();
    }

    // -------------------------------------------------------------------------
    // getConcert
    // -------------------------------------------------------------------------

    @Test
    void should_return_concert_detail_with_ticket_links_when_concert_exists() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        ConcertArtist concertArtist = buildConcertArtist(CONCERT_ID, ARTIST_ID);
        Artist artist = buildArtist(ARTIST_ID, "YOASOBI");
        ConcertBookingLink bookingLink = ConcertBookingLink.builder()
                .id(1L)
                .concertId(CONCERT_ID)
                .name("인터파크")
                .url("https://ticket.interpark.com")
                .build();

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of(concertArtist));
        given(artistRepository.findAllById(any())).willReturn(List.of(artist));
        given(concertBookingLinkRepository.findByConcertId(CONCERT_ID)).willReturn(List.of(bookingLink));
        given(userConcertCalendarRepository.existsByUserIdAndConcertId(USER_ID, CONCERT_ID)).willReturn(false);

        // when
        ConcertDetailResponse response = concertService.getConcert(CONCERT_ID, USER_ID);

        // then
        assertThat(response.id()).isEqualTo(CONCERT_ID);
        assertThat(response.artists()).containsExactly(new ArtistSummary(ARTIST_ID, "YOASOBI", null));
        assertThat(response.posterUrl()).isEqualTo("https://example.com/poster.jpg");
        assertThat(response.ticketLinks()).hasSize(1);
        assertThat(response.ticketLinks().get(0).label()).isEqualTo("인터파크");
        assertThat(response.isInCalendar()).isFalse();
        verify(concertRepository).incrementViewCount(CONCERT_ID);
    }

    @Test
    void should_return_is_in_calendar_true_when_user_has_concert_in_calendar() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());
        given(concertBookingLinkRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());
        given(userConcertCalendarRepository.existsByUserIdAndConcertId(USER_ID, CONCERT_ID)).willReturn(true);

        // when
        ConcertDetailResponse response = concertService.getConcert(CONCERT_ID, USER_ID);

        // then
        assertThat(response.isInCalendar()).isTrue();
    }

    @Test
    void should_return_is_in_calendar_false_when_user_id_is_null() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());
        given(concertBookingLinkRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());

        // when
        ConcertDetailResponse response = concertService.getConcert(CONCERT_ID, null);

        // then
        assertThat(response.isInCalendar()).isFalse();
    }

    @Test
    void should_return_empty_poster_urls_when_poster_url_is_null() {
        // given
        Concert concert = Concert.builder()
                .id(CONCERT_ID)
                .kopisId("kopis-1")
                .title("공연")
                .startDate(LocalDate.of(2025, 6, 1))
                .endDate(LocalDate.of(2025, 6, 3))
                .venueName("올림픽공원")
                .posterUrl(null)
                .status(ConcertStatus.UPCOMING)
                .viewCount(0L)
                .kopisUpdateDate(LocalDate.now())
                .build();

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());
        given(concertBookingLinkRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());

        // when
        ConcertDetailResponse response = concertService.getConcert(CONCERT_ID, null);

        // then
        assertThat(response.imageUrls()).isEmpty();
        assertThat(response.posterUrl()).isNull();
    }

    @Test
    void should_throw_concert_not_found_when_concert_does_not_exist() {
        // given
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> concertService.getConcert(CONCERT_ID, USER_ID))
                .isInstanceOf(ConcertNotFoundException.class)
                .hasMessage(ErrorCode.CONCERT_NOT_FOUND.getMessage());
    }

    @Test
    void should_throw_concert_not_found_when_concert_is_excluded() {
        // given
        Concert excludedConcert = buildConcert(CONCERT_ID, ConcertStatus.EXCLUDED);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(excludedConcert));

        // when & then
        assertThatThrownBy(() -> concertService.getConcert(CONCERT_ID, null))
                .isInstanceOf(ConcertNotFoundException.class)
                .hasMessage(ErrorCode.CONCERT_NOT_FOUND.getMessage());
    }

    // -------------------------------------------------------------------------
    // getConcert — 평점 집계 매핑
    // -------------------------------------------------------------------------

    @Test
    void should_return_rating_summary_when_concert_has_ratings() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        RatingSummary ratingSummary = new RatingSummary(4.5, 12L);

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());
        given(concertBookingLinkRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());
        given(ratingService.getSummaries(RatingTargetType.CONCERT, List.of(CONCERT_ID)))
                .willReturn(Map.of(CONCERT_ID, ratingSummary));

        // when
        ConcertDetailResponse response = concertService.getConcert(CONCERT_ID, null);

        // then
        assertThat(response.averageRating()).isEqualTo(4.5);
        assertThat(response.ratingCount()).isEqualTo(12L);
    }

    @Test
    void should_return_null_average_rating_and_zero_rating_count_when_concert_has_no_ratings() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());
        given(concertBookingLinkRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());
        given(ratingService.getSummaries(RatingTargetType.CONCERT, List.of(CONCERT_ID)))
                .willReturn(Map.of());

        // when
        ConcertDetailResponse response = concertService.getConcert(CONCERT_ID, null);

        // then
        assertThat(response.averageRating()).isNull();
        assertThat(response.ratingCount()).isZero();
    }

    // -------------------------------------------------------------------------
    // getSetlist
    // -------------------------------------------------------------------------

    private static final String SETLIST_FM_ID = "63de4613";
    private static final SetlistResponse FETCHED_SETLIST = new SetlistResponse(
            List.of(new SetlistTrackDto(1, "Pale Blue"), new SetlistTrackDto(2, "KICK BACK")),
            "https://www.setlist.fm/setlist/kenshi-yonezu/2025/kspo-dome-63de4613.html");

    private Setlist buildSetlist(Long id, String setlistFmId, LocalDateTime collectedAt) {
        return Setlist.builder()
                .id(id)
                .concertId(CONCERT_ID)
                .setlistFmId(setlistFmId)
                .collectedAt(collectedAt)
                .build();
    }

    private void givenMatchedSetlist() {
        given(setlistRepository.findFirstByConcertIdOrderByCollectedAtDesc(CONCERT_ID))
                .willReturn(Optional.of(buildSetlist(1L, SETLIST_FM_ID, LocalDateTime.of(2025, 6, 4, 0, 0))));
    }

    @Test
    void should_throw_concert_not_found_when_concert_does_not_exist_for_setlist() {
        // given
        given(setlistRepository.findFirstByConcertIdOrderByCollectedAtDesc(CONCERT_ID)).willReturn(Optional.empty());
        given(concertRepository.existsById(CONCERT_ID)).willReturn(false);

        // when & then
        assertThatThrownBy(() -> concertService.getSetlist(CONCERT_ID))
                .isInstanceOf(ConcertNotFoundException.class)
                .hasMessage(ErrorCode.CONCERT_NOT_FOUND.getMessage());
    }

    @Test
    void should_return_empty_tracks_and_null_source_url_when_no_setlist_matched_to_concert() {
        // given
        given(setlistRepository.findFirstByConcertIdOrderByCollectedAtDesc(CONCERT_ID)).willReturn(Optional.empty());
        given(concertRepository.existsById(CONCERT_ID)).willReturn(true);

        // when
        SetlistResponse result = concertService.getSetlist(CONCERT_ID);

        // then
        assertThat(result.tracks()).isEmpty();
        assertThat(result.sourceUrl()).isNull();
    }

    @Test
    void should_not_call_cache_or_setlist_fm_when_no_setlist_matched_to_concert() {
        // given
        given(setlistRepository.findFirstByConcertIdOrderByCollectedAtDesc(CONCERT_ID)).willReturn(Optional.empty());
        given(concertRepository.existsById(CONCERT_ID)).willReturn(true);

        // when
        concertService.getSetlist(CONCERT_ID);

        // then
        verifyNoInteractions(setlistCacheRepository, setlistFmClient);
    }

    @Test
    void should_skip_concert_existence_check_when_setlist_matched() {
        // given
        givenMatchedSetlist();
        given(setlistCacheRepository.find(SETLIST_FM_ID)).willReturn(Optional.of(FETCHED_SETLIST));

        // when
        concertService.getSetlist(CONCERT_ID);

        // then
        verify(concertRepository, never()).existsById(any());
    }

    @Test
    void should_return_cached_setlist_without_calling_setlist_fm_when_cache_hit() {
        // given
        givenMatchedSetlist();
        given(setlistCacheRepository.find(SETLIST_FM_ID)).willReturn(Optional.of(FETCHED_SETLIST));

        // when
        SetlistResponse result = concertService.getSetlist(CONCERT_ID);

        // then
        assertThat(result).isEqualTo(FETCHED_SETLIST);
        verifyNoInteractions(setlistFmClient);
    }

    @Test
    void should_return_fetched_setlist_and_save_to_cache_when_cache_miss() {
        // given
        givenMatchedSetlist();
        given(setlistCacheRepository.find(SETLIST_FM_ID)).willReturn(Optional.empty());
        given(setlistFmClient.getSetlist(SETLIST_FM_ID)).willReturn(Optional.of(FETCHED_SETLIST));

        // when
        SetlistResponse result = concertService.getSetlist(CONCERT_ID);

        // then
        assertThat(result).isEqualTo(FETCHED_SETLIST);
        verify(setlistCacheRepository).save(SETLIST_FM_ID, FETCHED_SETLIST);
    }

    @Test
    void should_return_and_cache_empty_setlist_when_setlist_deleted_on_setlist_fm() {
        // given
        givenMatchedSetlist();
        given(setlistCacheRepository.find(SETLIST_FM_ID)).willReturn(Optional.empty());
        given(setlistFmClient.getSetlist(SETLIST_FM_ID)).willReturn(Optional.empty());

        // when
        SetlistResponse result = concertService.getSetlist(CONCERT_ID);

        // then
        assertThat(result.tracks()).isEmpty();
        assertThat(result.sourceUrl()).isNull();
        verify(setlistCacheRepository).save(SETLIST_FM_ID, result);
    }

    @Test
    void should_propagate_setlist_unavailable_without_caching_when_setlist_fm_fails() {
        // given
        givenMatchedSetlist();
        given(setlistCacheRepository.find(SETLIST_FM_ID)).willReturn(Optional.empty());
        given(setlistFmClient.getSetlist(SETLIST_FM_ID)).willThrow(new SetlistUnavailableException());

        // when & then
        assertThatThrownBy(() -> concertService.getSetlist(CONCERT_ID))
                .isInstanceOf(SetlistUnavailableException.class)
                .hasMessage(ErrorCode.SETLIST_TEMPORARILY_UNAVAILABLE.getMessage());
        verify(setlistCacheRepository, never()).save(any(), any());
    }

    // -------------------------------------------------------------------------
    // ticketOpenAt 매핑
    // -------------------------------------------------------------------------

    @Test
    void should_include_ticket_open_at_in_summary_when_concert_has_ticket_open_at() {
        // given
        LocalDateTime ticketOpenAt = LocalDateTime.of(2025, 5, 1, 10, 0);
        Concert concert = Concert.builder()
                .id(CONCERT_ID)
                .kopisId("kopis-1")
                .title("공연")
                .startDate(LocalDate.of(2025, 6, 1))
                .endDate(LocalDate.of(2025, 6, 3))
                .venueName("올림픽공원")
                .status(ConcertStatus.UPCOMING)
                .viewCount(0L)
                .kopisUpdateDate(LocalDate.now())
                .ticketOpenAt(ticketOpenAt)
                .build();
        given(concertRepository.findTop10Popular(anyList())).willReturn(List.of(concert));
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());

        // when
        List<ConcertSummaryResponse> result = concertService.getPopularConcerts(null);

        // then
        assertThat(result.get(0).ticketOpenAt()).isEqualTo(ticketOpenAt);
    }

    @Test
    void should_include_ticket_open_at_in_detail_when_concert_has_ticket_open_at() {
        // given
        LocalDateTime ticketOpenAt = LocalDateTime.of(2025, 5, 1, 10, 0);
        Concert concert = Concert.builder()
                .id(CONCERT_ID)
                .kopisId("kopis-1")
                .title("공연")
                .startDate(LocalDate.of(2025, 6, 1))
                .endDate(LocalDate.of(2025, 6, 3))
                .venueName("올림픽공원")
                .status(ConcertStatus.UPCOMING)
                .viewCount(0L)
                .kopisUpdateDate(LocalDate.now())
                .ticketOpenAt(ticketOpenAt)
                .build();
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());
        given(concertBookingLinkRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());

        // when
        ConcertDetailResponse response = concertService.getConcert(CONCERT_ID, null);

        // then
        assertThat(response.ticketOpenAt()).isEqualTo(ticketOpenAt);
    }

    // -------------------------------------------------------------------------
    // getTicketingConcerts
    // -------------------------------------------------------------------------

    @Test
    void should_return_upcoming_ticketing_concerts_ordered_by_ticket_open_at() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findUpcomingTicketing(any(LocalDateTime.class), anyList(), any(Pageable.class)))
                .willReturn(List.of(concert));
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());

        // when
        List<ConcertSummaryResponse> result = concertService.getTicketingConcerts(null, false);

        // then
        assertThat(result).hasSize(1);
        assertThat(result.get(0).id()).isEqualTo(CONCERT_ID);
    }

    @Test
    void should_return_following_ticketing_concerts_when_following_is_true() {
        // given
        UserFollowArtist follow = UserFollowArtist.builder().userId(USER_ID).artistId(ARTIST_ID).build();
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(userFollowArtistRepository.findByUserId(USER_ID)).willReturn(List.of(follow));
        given(concertRepository.findUpcomingTicketingByArtistIds(any(LocalDateTime.class), anyList(), eq(List.of(ARTIST_ID)), any(Pageable.class)))
                .willReturn(List.of(concert));
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());

        // when
        List<ConcertSummaryResponse> result = concertService.getTicketingConcerts(USER_ID, true);

        // then
        assertThat(result).hasSize(1);
        assertThat(result.get(0).id()).isEqualTo(CONCERT_ID);
    }

    @Test
    void should_return_empty_list_when_following_is_true_and_user_follows_no_artists() {
        // given
        given(userFollowArtistRepository.findByUserId(USER_ID)).willReturn(List.of());

        // when
        List<ConcertSummaryResponse> result = concertService.getTicketingConcerts(USER_ID, true);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    void should_query_with_page_size_20_when_getting_ticketing_concerts() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findUpcomingTicketing(any(LocalDateTime.class), anyList(), any(Pageable.class)))
                .willReturn(List.of(concert));
        given(concertArtistRepository.findByConcertIdIn(any())).willReturn(List.of());

        // when
        concertService.getTicketingConcerts(null, false);

        // then
        verify(concertRepository).findUpcomingTicketing(any(LocalDateTime.class), anyList(), eq(PageRequest.of(0, 20)));
    }

    // -------------------------------------------------------------------------
    // getRecentSetlists
    // -------------------------------------------------------------------------

    /** ID가 1..count인 후보 공연과 setlist.fm ID "fm-{공연 ID}"인 매칭을 스텁한다. */
    private void givenRecentCandidates(int size, int count) {
        List<Concert> candidates = LongStream.rangeClosed(1, count)
                .mapToObj(id -> buildConcert(id, ConcertStatus.ENDED)).toList();
        given(concertRepository.findRecentWithSetlist(ConcertStatus.ENDED, PageRequest.of(0, size + 2)))
                .willReturn(candidates);
        given(setlistRepository.findByConcertIdIn(any())).willReturn(candidates.stream()
                .map(concert -> buildRecentSetlist(concert.getId(), "fm-" + concert.getId(), 1)).toList());
    }

    private Setlist buildRecentSetlist(Long concertId, String setlistFmId, int collectedDay) {
        return Setlist.builder().concertId(concertId).setlistFmId(setlistFmId)
                .collectedAt(LocalDateTime.of(2026, 12, collectedDay, 6, 0)).build();
    }

    private SetlistResponse buildTracks(int count) {
        return new SetlistResponse(
                IntStream.rangeClosed(1, count).mapToObj(i -> new SetlistTrackDto(i, "곡 " + i)).toList(),
                "https://www.setlist.fm/setlist/" + count);
    }

    @Test
    void should_return_empty_list_when_no_recent_candidate() {
        // given
        given(concertRepository.findRecentWithSetlist(any(), any())).willReturn(List.of());

        // when
        List<RecentSetlistResponse> result = concertService.getRecentSetlists(3, null);

        // then
        assertThat(result).isEmpty();
        verifyNoInteractions(setlistRepository, setlistCacheRepository, setlistFmClient);
    }

    @Test
    void should_return_first_size_candidates_in_order_with_preview_tracks_when_all_cached() {
        // given
        givenRecentCandidates(2, 4);
        given(setlistCacheRepository.find(any())).willReturn(Optional.of(buildTracks(5)));

        // when
        List<RecentSetlistResponse> result = concertService.getRecentSetlists(2, null);

        // then
        assertThat(result).extracting(item -> item.concert().id()).containsExactly(1L, 2L);
        assertThat(result.getFirst().trackCount()).isEqualTo(5);
        assertThat(result.getFirst().previewTracks()).extracting(SetlistTrackDto::order).containsExactly(1, 2, 3);
        assertThat(result.getFirst().sourceUrl()).isEqualTo("https://www.setlist.fm/setlist/5");
        verifyNoInteractions(setlistFmClient);
    }

    @Test
    void should_fill_from_extra_candidates_when_some_setlists_are_empty_or_failed() {
        // given
        givenRecentCandidates(2, 4);
        given(setlistCacheRepository.find(any())).willReturn(Optional.empty());
        given(setlistFmClient.getSetlist("fm-1")).willThrow(new SetlistUnavailableException());
        given(setlistFmClient.getSetlist("fm-2")).willReturn(Optional.of(buildTracks(1)));
        given(setlistFmClient.getSetlist("fm-3")).willReturn(Optional.empty());
        given(setlistFmClient.getSetlist("fm-4")).willReturn(Optional.of(buildTracks(4)));

        // when
        List<RecentSetlistResponse> result = concertService.getRecentSetlists(2, null);

        // then
        assertThat(result).extracting(item -> item.concert().id()).containsExactly(2L, 4L);
        assertThat(result).extracting(RecentSetlistResponse::trackCount).containsExactly(1, 4);
        verify(setlistCacheRepository, never()).save(eq("fm-1"), any());
        verify(setlistCacheRepository).save("fm-2", buildTracks(1));
    }

    @Test
    void should_return_empty_list_without_caching_when_all_setlists_failed() {
        // given
        givenRecentCandidates(3, 5);
        given(setlistCacheRepository.find(any())).willReturn(Optional.empty());
        given(setlistFmClient.getSetlist(any())).willThrow(new SetlistUnavailableException());

        // when
        List<RecentSetlistResponse> result = concertService.getRecentSetlists(3, null);

        // then
        assertThat(result).isEmpty();
        verify(setlistCacheRepository, never()).save(any(), any());
    }

    @Test
    void should_use_latest_collected_setlist_when_concert_has_multiple_matches() {
        // given
        given(concertRepository.findRecentWithSetlist(any(), any()))
                .willReturn(List.of(buildConcert(CONCERT_ID, ConcertStatus.ENDED)));
        given(setlistRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of(
                buildRecentSetlist(CONCERT_ID, "old", 1),
                buildRecentSetlist(CONCERT_ID, "latest", 3),
                buildRecentSetlist(CONCERT_ID, "middle", 2)));
        given(setlistCacheRepository.find("latest")).willReturn(Optional.of(buildTracks(2)));

        // when
        List<RecentSetlistResponse> result = concertService.getRecentSetlists(3, null);

        // then
        assertThat(result).extracting(RecentSetlistResponse::trackCount).containsExactly(2);
    }

    @Test
    void should_return_cached_setlists_at_deadline_with_two_concurrent_calls_when_setlist_fm_hangs() {
        // given
        givenRecentCandidates(10, 12);
        given(setlistCacheRepository.find(any())).willReturn(Optional.empty());
        given(setlistCacheRepository.find("fm-12")).willReturn(Optional.of(buildTracks(3)));
        CountDownLatch release = new CountDownLatch(1);
        given(setlistFmClient.getSetlist(any())).willAnswer(invocation -> {
            release.await();
            return Optional.of(buildTracks(3));
        });

        // when
        long start = System.nanoTime();
        List<RecentSetlistResponse> result = concertService.getRecentSetlists(10, null);
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;

        // then
        assertThat(result).extracting(item -> item.concert().id()).containsExactly(12L);
        assertThat(elapsedMillis).isBetween(3_900L, 5_000L);
        release.countDown();
        // 시작한 2건은 끝나서 캐시에 남고, 대기하던 조회는 취소돼 호출되지 않는다
        verify(setlistCacheRepository, timeout(2_000).times(2)).save(any(), any());
        verify(setlistFmClient, times(2)).getSetlist(any());
    }
}
