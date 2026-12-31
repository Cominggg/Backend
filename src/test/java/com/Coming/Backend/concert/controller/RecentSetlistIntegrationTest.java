package com.Coming.Backend.concert.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 비로그인 요청을 실제 보안 체인·DB·Redis로 확인한다. setlist.fm만 mock으로 대체한다.
 */
@SpringBootTest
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
        if (concert == null) {
            return;
        }
        setlistRepository.delete(setlist);
        concertRepository.delete(concert);
        redisTemplate.delete("SETLIST_FM:" + setlistFmId);
    }

    @Test
    void should_return_recent_setlist_without_holding_db_connection_when_anonymous() throws Exception {
        // given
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
        setlist = setlistRepository.save(Setlist.builder()
                .concertId(concert.getId())
                .setlistFmId(setlistFmId)
                .collectedAt(LocalDateTime.of(2026, 12, 1, 6, 0))
                .build());
        AtomicInteger activeConnections = new AtomicInteger(-1);
        given(setlistFmClient.getSetlist(any())).willAnswer(invocation -> {
            activeConnections.set(dataSource.getHikariPoolMXBean().getActiveConnections());
            return Optional.of(new SetlistResponse(List.of(new SetlistTrackDto(1, "DANBIRA")), null));
        });

        // when & then
        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(get("/api/concerts/setlists/recent").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].concert.id").value(concert.getId()))
                .andExpect(jsonPath("$[0].concert.isInCalendar").value(false))
                .andExpect(jsonPath("$[0].trackCount").value(1))
                .andExpect(jsonPath("$[0].previewTracks[0].title").value("DANBIRA"));
        assertThat(activeConnections).hasValue(0);
        assertThat(redisTemplate.hasKey("SETLIST_FM:" + setlistFmId)).isTrue();
    }

    // size 범위 검증은 @Validated 프록시가 있어야 동작해 단독 MockMvc 테스트로는 확인할 수 없다
    @ParameterizedTest
    @ValueSource(strings = {"0", "11", "-1"})
    void should_return_400_when_size_is_out_of_range(String size) throws Exception {
        // when & then
        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(get("/api/concerts/setlists/recent").param("size", size))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(setlistFmClient);
    }
}
