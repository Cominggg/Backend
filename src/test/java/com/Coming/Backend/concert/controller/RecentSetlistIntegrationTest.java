package com.Coming.Backend.concert.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Coming.Backend.concert.client.SetlistFmClient;
import com.Coming.Backend.concert.dto.SetlistResponse;
import com.Coming.Backend.concert.dto.SetlistTrackDto;
import com.Coming.Backend.concert.entity.Concert;
import com.Coming.Backend.concert.entity.ConcertStatus;
import com.Coming.Backend.concert.entity.Setlist;
import com.Coming.Backend.concert.repository.ConcertRepository;
import com.Coming.Backend.concert.repository.SetlistRepository;
import com.zaxxer.hikari.HikariDataSource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 셋리스트 API의 비로그인 요청을 실제 보안 체인·DB·Redis로 확인한다. setlist.fm만 mock으로 대체한다.
 * 커넥션 풀이 1개라, 요청 하나가 커넥션을 2개 잡으면 대기 시간 초과로 실패한다.
 */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=1",
        "spring.datasource.hikari.connection-timeout=2000",
        // Flyway는 기동할 때 커넥션을 2개 쓰므로 풀 밖에서 연결한다
        "spring.flyway.url=${spring.datasource.url}",
        "spring.flyway.user=${spring.datasource.username}",
        "spring.flyway.password=${spring.datasource.password}"})
class RecentSetlistIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ConcertRepository concertRepository;

    @Autowired
    private SetlistRepository setlistRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private HikariDataSource dataSource;

    @MockitoBean
    private SetlistFmClient setlistFmClient;

    private final String setlistFmId = UUID.randomUUID().toString();
    private Concert concert;
    private Setlist setlist;

    @AfterEach
    void tearDown() {
        if (setlist != null) {
            setlistRepository.delete(setlist);
        }
        if (concert != null) {
            concertRepository.delete(concert);
        }
        redisTemplate.delete("SETLIST_FM:" + setlistFmId);
    }

    private void saveEndedConcert() {
        // 로컬 DB의 기존 공연보다 앞에 오도록 먼 미래 날짜로 저장한다
        concert = concertRepository.save(Concert.builder()
                .title("최근 셋리스트 " + setlistFmId)
                .startDate(LocalDate.of(2999, 12, 31))
                .endDate(LocalDate.of(2999, 12, 31))
                .venueName("롤링홀")
                .status(ConcertStatus.ENDED)
                .viewCount(0L)
                .kopisUpdateDate(LocalDate.of(2026, 10, 1))
                .build());
    }

    private void saveMatchedSetlist() {
        setlist = setlistRepository.save(Setlist.builder()
                .concertId(concert.getId())
                .setlistFmId(setlistFmId)
                .collectedAt(LocalDateTime.of(2026, 12, 1, 6, 0))
                .build());
    }

    /** 자기 셋리스트를 조회하는 순간의 사용 중 커넥션 수를 기록한다. */
    private AtomicInteger recordActiveConnectionsDuringFetch() {
        AtomicInteger activeConnections = new AtomicInteger(-1);
        // 로컬 DB의 다른 공연도 후보가 될 수 있다. 가짜 곡이 캐시에 남거나 재호출 차단이 걸리지 않는 예외로 막는다
        given(setlistFmClient.getSetlist(any())).willThrow(new IllegalStateException("테스트 대상이 아닌 셋리스트"));
        willAnswer(invocation -> {
            activeConnections.set(dataSource.getHikariPoolMXBean().getActiveConnections());
            return Optional.of(new SetlistResponse(List.of(new SetlistTrackDto(1, "DANBIRA")), null));
        }).given(setlistFmClient).getSetlist(setlistFmId);
        return activeConnections;
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build().perform(request);
    }

    @Test
    void should_return_recent_setlist_with_single_connection_pool_when_anonymous() throws Exception {
        // given
        saveEndedConcert();
        saveMatchedSetlist();
        AtomicInteger activeConnections = recordActiveConnectionsDuringFetch();

        // when & then
        perform(get("/api/concerts/setlists/recent").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].concert.id").value(concert.getId()))
                .andExpect(jsonPath("$[0].concert.isInCalendar").value(false))
                .andExpect(jsonPath("$[0].trackCount").value(1))
                .andExpect(jsonPath("$[0].previewTracks[0].title").value("DANBIRA"));
        assertThat(activeConnections).hasValue(0);
        assertThat(redisTemplate.hasKey("SETLIST_FM:" + setlistFmId)).isTrue();
    }

    @Test
    void should_not_hold_db_connection_during_fetch_when_getting_concert_setlist() throws Exception {
        // given
        saveEndedConcert();
        saveMatchedSetlist();
        AtomicInteger activeConnections = recordActiveConnectionsDuringFetch();

        // when & then
        perform(get("/api/concerts/{id}/setlist", concert.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tracks[0].title").value("DANBIRA"));
        assertThat(activeConnections).hasValue(0);
    }

    @Test
    void should_return_empty_tracks_with_single_connection_pool_when_concert_has_no_setlist() throws Exception {
        // given
        saveEndedConcert();

        // when & then
        perform(get("/api/concerts/{id}/setlist", concert.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tracks").isEmpty());
        verifyNoInteractions(setlistFmClient);
    }

    // size 범위 검증은 @Validated 프록시가 있어야 동작해 단독 MockMvc 테스트로는 확인할 수 없다
    @ParameterizedTest
    @ValueSource(strings = {"0", "11", "-1"})
    void should_return_400_when_size_is_out_of_range(String size) throws Exception {
        // when & then
        perform(get("/api/concerts/setlists/recent").param("size", size))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(setlistFmClient);
    }
}
