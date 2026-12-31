package com.Coming.Backend.concert.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.Coming.Backend.common.util.LikeEscapeUtils;
import com.Coming.Backend.concert.entity.Concert;
import com.Coming.Backend.concert.entity.ConcertStatus;
import com.Coming.Backend.concert.entity.Setlist;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.util.StreamUtils;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ConcertRepositoryTest {

    @Autowired
    private ConcertRepository concertRepository;

    @Autowired
    private SetlistRepository setlistRepository;

    @Autowired
    private TestEntityManager entityManager;

    private static final List<ConcertStatus> HIDDEN = List.of(ConcertStatus.EXCLUDED, ConcertStatus.PENDING);

    // 로컬 DB의 기존 공연보다 앞에 오도록 먼 미래 날짜로 저장하고 startDate DESC로 조회한다
    private static final LocalDate FAR_FUTURE = LocalDate.of(2999, 12, 31);
    private static final Pageable FAR_FUTURE_FIRST = PageRequest.of(0, 50,
            Sort.by(Sort.Direction.DESC, "startDate").and(Sort.by("id")));

    private final String uniqueTitle = "issue137-" + UUID.randomUUID();

    private Concert saveConcert(ConcertStatus status) {
        return saveConcert(status, FAR_FUTURE);
    }

    private Concert saveConcert(ConcertStatus status, LocalDate startDate) {
        return saveConcert(uniqueTitle + " " + status.name(), status, startDate);
    }

    private Concert saveConcertTitled(String title) {
        return saveConcert(title, ConcertStatus.UPCOMING, FAR_FUTURE);
    }

    private Concert saveConcert(String title, ConcertStatus status, LocalDate startDate) {
        return concertRepository.save(Concert.builder()
                .title(title)
                .startDate(startDate)
                .endDate(startDate)
                .venueName("올림픽공원 KSPO DOME")
                .status(status)
                .viewCount(0L)
                .kopisUpdateDate(LocalDate.of(2026, 10, 1))
                .build());
    }

    private Page<Concert> findConcerts(List<ConcertStatus> statuses) {
        return concertRepository.findConcerts(HIDDEN, statuses, null, null, false, LocalDateTime.now(), FAR_FUTURE_FIRST);
    }

    private String likeQuery() {
        return LikeEscapeUtils.containsPattern(uniqueTitle);
    }

    @Test
    void should_return_concerts_of_all_given_statuses_when_multiple_statuses_given() {
        // given
        Concert upcoming = saveConcert(ConcertStatus.UPCOMING);
        Concert ongoing = saveConcert(ConcertStatus.ONGOING);
        Concert ended = saveConcert(ConcertStatus.ENDED);

        // when
        Page<Concert> result = findConcerts(List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING));

        // then
        assertThat(result.getContent()).extracting(Concert::getId)
                .contains(upcoming.getId(), ongoing.getId())
                .doesNotContain(ended.getId());
    }

    @Test
    void should_return_only_matching_status_when_single_status_given() {
        // given
        Concert upcoming = saveConcert(ConcertStatus.UPCOMING);
        Concert ongoing = saveConcert(ConcertStatus.ONGOING);
        Concert ended = saveConcert(ConcertStatus.ENDED);

        // when
        Page<Concert> result = findConcerts(List.of(ConcertStatus.UPCOMING));

        // then
        assertThat(result.getContent()).extracting(Concert::getId)
                .contains(upcoming.getId())
                .doesNotContain(ongoing.getId(), ended.getId());
    }

    @Test
    void should_return_all_visible_statuses_when_statuses_is_null() {
        // given
        Concert upcoming = saveConcert(ConcertStatus.UPCOMING);
        Concert ongoing = saveConcert(ConcertStatus.ONGOING);
        Concert ended = saveConcert(ConcertStatus.ENDED);
        Concert cancelled = saveConcert(ConcertStatus.CANCELLED);
        Concert excluded = saveConcert(ConcertStatus.EXCLUDED);
        Concert pending = saveConcert(ConcertStatus.PENDING);

        // when
        Page<Concert> result = findConcerts(null);

        // then
        assertThat(result.getContent()).extracting(Concert::getId)
                .contains(upcoming.getId(), ongoing.getId(), ended.getId(), cancelled.getId())
                .doesNotContain(excluded.getId(), pending.getId());
    }

    @Test
    void should_exclude_hidden_concerts_when_hidden_statuses_requested() {
        // given
        Concert upcoming = saveConcert(ConcertStatus.UPCOMING);
        Concert excluded = saveConcert(ConcertStatus.EXCLUDED);
        Concert pending = saveConcert(ConcertStatus.PENDING);

        // when
        Page<Concert> result = findConcerts(List.of(ConcertStatus.UPCOMING, ConcertStatus.EXCLUDED, ConcertStatus.PENDING));

        // then
        assertThat(result.getContent()).extracting(Concert::getId)
                .contains(upcoming.getId())
                .doesNotContain(excluded.getId(), pending.getId());
    }

    @Test
    void should_return_matching_concerts_and_total_count_when_search_with_multiple_statuses() {
        // given
        Concert upcoming = saveConcert(ConcertStatus.UPCOMING);
        saveConcert(ConcertStatus.ONGOING);
        saveConcert(ConcertStatus.ENDED);
        saveConcert(ConcertStatus.EXCLUDED);

        // when
        Page<Concert> result = concertRepository.searchConcerts(HIDDEN, List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING),
                null, null, false, LocalDateTime.now(), likeQuery(), PageRequest.of(0, 1, Sort.by("id")));

        // then
        assertThat(result.getContent()).extracting(Concert::getId).containsExactly(upcoming.getId());
        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getTotalPages()).isEqualTo(2);
    }

    @Test
    void should_return_all_concerts_in_id_order_without_duplicates_when_paging_concerts_with_same_start_date() {
        // given
        LocalDate sameDate = LocalDate.of(2027, 5, 1);
        List<Long> savedIds = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            savedIds.add(saveConcert(ConcertStatus.UPCOMING, sameDate).getId());
        }
        Sort sort = Sort.by("startDate").and(Sort.by("id"));

        // when
        List<Long> pagedIds = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            Page<Concert> result = concertRepository.searchConcerts(HIDDEN, null, null, null, false, LocalDateTime.now(),
                    likeQuery(), PageRequest.of(page, 2, sort));
            result.getContent().forEach(concert -> pagedIds.add(concert.getId()));
        }

        // then
        assertThat(pagedIds).containsExactlyElementsOf(savedIds.stream().sorted().toList());
    }

    @Test
    void should_match_percent_literally_when_mention_search_query_is_escaped() {
        // given
        Concert literal = saveConcertTitled(uniqueTitle + " 100% LIVE");
        saveConcertTitled(uniqueTitle + " 1000 LIVE");

        // when
        Page<Concert> result = concertRepository.searchByTitleForMention(
                HIDDEN, LikeEscapeUtils.containsPattern(uniqueTitle + " 100%"), PageRequest.of(0, 20));

        // then
        assertThat(result.getContent()).extracting(Concert::getId)
                .containsExactly(literal.getId());
        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    void should_match_underscore_literally_when_mention_search_query_is_escaped() {
        // given
        Concert literal = saveConcertTitled(uniqueTitle + " A_B TOUR");
        saveConcertTitled(uniqueTitle + " AXB TOUR");

        // when
        Page<Concert> result = concertRepository.searchByTitleForMention(
                HIDDEN, LikeEscapeUtils.containsPattern(uniqueTitle + " a_b"), PageRequest.of(0, 20));

        // then
        assertThat(result.getContent()).extracting(Concert::getId)
                .containsExactly(literal.getId());
    }

    @Test
    void should_match_wildcards_literally_when_search_query_is_escaped() {
        // given
        Concert literal = saveConcertTitled(uniqueTitle + " 100%_A");
        saveConcertTitled(uniqueTitle + " 1000XA");

        // when
        Page<Concert> result = concertRepository.searchConcerts(HIDDEN, null, null, null, false, LocalDateTime.now(),
                LikeEscapeUtils.containsPattern(uniqueTitle + " 100%_a"), PageRequest.of(0, 20));

        // then
        assertThat(result.getContent()).extracting(Concert::getId).containsExactly(literal.getId());
        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    // -------------------------------------------------------------------------
    // findTop10Popular
    // -------------------------------------------------------------------------

    private static final List<ConcertStatus> POPULAR_STATUSES = List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING);

    // 로컬 DB의 기존 공연보다 앞에 오도록 큰 조회수를 준다
    private Long savePopularConcert(ConcertStatus status, long extraViewCount) {
        return concertRepository.save(Concert.builder()
                .title(uniqueTitle)
                .startDate(FAR_FUTURE)
                .endDate(FAR_FUTURE)
                .venueName("올림픽공원 KSPO DOME")
                .status(status)
                .viewCount(1_000_000_000L + extraViewCount)
                .kopisUpdateDate(LocalDate.of(2026, 10, 1))
                .build()).getId();
    }

    @Test
    void should_return_only_given_statuses_in_view_count_order_when_finding_popular() {
        // given
        Long upcoming = savePopularConcert(ConcertStatus.UPCOMING, 1);
        Long ongoing = savePopularConcert(ConcertStatus.ONGOING, 2);
        Long ended = savePopularConcert(ConcertStatus.ENDED, 3);
        Long cancelled = savePopularConcert(ConcertStatus.CANCELLED, 4);
        Long excluded = savePopularConcert(ConcertStatus.EXCLUDED, 5);
        Long pending = savePopularConcert(ConcertStatus.PENDING, 6);

        // when
        List<Concert> result = concertRepository.findTop10Popular(POPULAR_STATUSES);

        // then
        assertThat(result).extracting(Concert::getId)
                .startsWith(ongoing, upcoming)
                .doesNotContain(ended, cancelled, excluded, pending);
    }

    @Test
    void should_return_latest_10_by_id_when_more_than_10_popular_concerts_have_same_view_count() {
        // given
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            ids.add(savePopularConcert(ConcertStatus.UPCOMING, 0));
        }

        // when
        List<Concert> result = concertRepository.findTop10Popular(POPULAR_STATUSES);

        // then
        assertThat(result).extracting(Concert::getId)
                .containsExactlyElementsOf(ids.reversed().subList(0, 10));
    }

    // -------------------------------------------------------------------------
    // findRecentWithSetlist
    // -------------------------------------------------------------------------

    private Setlist saveSetlist(Concert concert) {
        return setlistRepository.save(Setlist.builder()
                .concertId(concert.getId())
                .setlistFmId(UUID.randomUUID().toString())
                .collectedAt(LocalDateTime.of(2026, 12, 1, 6, 0))
                .build());
    }

    @Test
    void should_return_ended_concerts_with_setlist_once_ordered_by_end_date_and_id_desc() {
        // given
        Concert older = saveConcert(ConcertStatus.ENDED, FAR_FUTURE.minusDays(1));
        Concert sameDayFirst = saveConcert(ConcertStatus.ENDED);
        Concert sameDaySecond = saveConcert(ConcertStatus.ENDED);
        Concert upcoming = saveConcert(ConcertStatus.UPCOMING);
        Concert cancelled = saveConcert(ConcertStatus.CANCELLED);
        saveConcert(ConcertStatus.ENDED); // 셋리스트 없음
        List.of(older, sameDayFirst, sameDayFirst, sameDaySecond, upcoming, cancelled).forEach(this::saveSetlist);

        // when
        List<Concert> result = concertRepository.findRecentWithSetlist(ConcertStatus.ENDED, PageRequest.of(0, 3));

        // then
        assertThat(result).extracting(Concert::getId)
                .containsExactly(sameDaySecond.getId(), sameDayFirst.getId(), older.getId());
    }

    @Test
    void should_return_all_setlists_of_given_concerts_only() {
        // given
        Concert first = saveConcert(ConcertStatus.ENDED);
        Concert second = saveConcert(ConcertStatus.ENDED);
        Concert other = saveConcert(ConcertStatus.ENDED);
        Setlist firstA = saveSetlist(first);
        Setlist firstB = saveSetlist(first);
        Setlist secondA = saveSetlist(second);
        saveSetlist(other);

        // when
        List<Setlist> result = setlistRepository.findByConcertIdIn(List.of(first.getId(), second.getId()));

        // then
        assertThat(result).extracting(Setlist::getId)
                .containsExactlyInAnyOrder(firstA.getId(), firstB.getId(), secondA.getId());
    }

    // -------------------------------------------------------------------------
    // V53__normalize_duplicated_concert_venue_name.sql
    // -------------------------------------------------------------------------

    @ParameterizedTest
    @CsvSource({
            "고척스카이돔 (고척스카이돔), 고척스카이돔",
            "KT&G 상상마당 라이브홀 [마포] (KT&G 상상마당 라이브홀 [마포] ), KT&G 상상마당 라이브홀 [마포]",
            "예스24 라이브홀 (구. 악스코리아) (예스24 라이브홀 (구. 악스코리아)), 예스24 라이브홀 (구. 악스코리아)",
            "무신사 개러지 (구. 왓챠홀) (무신사 개러지 (구. 왓챠홀) ), 무신사 개러지 (구. 왓챠홀)",
            "올림픽공원 (올림픽홀), 올림픽공원 (올림픽홀)",
            "예스24 라이브홀 (구. 악스코리아), 예스24 라이브홀 (구. 악스코리아)",
            "롤링홀 (롤링홀  ), 롤링홀 (롤링홀  )",
            "롤링홀, 롤링홀"
    })
    void should_collapse_only_duplicated_venue_name_when_v53_migration_runs(String before, String expected)
            throws IOException {
        // given
        Concert concert = saveConcert(ConcertStatus.UPCOMING);
        concert.update(null, null, null, null, before, null, null, null);
        entityManager.flush();
        String migrationSql = StreamUtils.copyToString(
                new ClassPathResource("db/migration/V53__normalize_duplicated_concert_venue_name.sql").getInputStream(),
                StandardCharsets.UTF_8);

        // when
        entityManager.getEntityManager().createNativeQuery(migrationSql).executeUpdate();
        entityManager.clear();

        // then
        assertThat(concertRepository.findById(concert.getId()).orElseThrow().getVenueName()).isEqualTo(expected);
    }
}
