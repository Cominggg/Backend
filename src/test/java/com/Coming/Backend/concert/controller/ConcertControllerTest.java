package com.Coming.Backend.concert.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Coming.Backend.common.exception.ErrorCode;
import com.Coming.Backend.common.exception.GlobalExceptionHandler;
import com.Coming.Backend.common.response.PageResponse;
import com.Coming.Backend.concert.dto.ArtistSummary;
import com.Coming.Backend.concert.dto.ConcertSummaryResponse;
import com.Coming.Backend.concert.dto.RecentSetlistResponse;
import com.Coming.Backend.concert.dto.SetlistTrackDto;
import com.Coming.Backend.concert.entity.ConcertStatus;
import com.Coming.Backend.concert.exception.ConcertNotFoundException;
import com.Coming.Backend.concert.service.ConcertService;
import com.Coming.Backend.rating.dto.RatingMeResponse;
import com.Coming.Backend.rating.entity.RatingTargetType;
import com.Coming.Backend.rating.exception.RatingTargetNotFoundException;
import com.Coming.Backend.rating.service.RatingService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

@ExtendWith(MockitoExtension.class)
class ConcertControllerTest {

    private MockMvc mockMvc;

    @Mock
    private ConcertService concertService;

    @Mock
    private RatingService ratingService;

    @InjectMocks
    private ConcertController concertController;

    private static final Long CONCERT_ID = 1L;
    private static final Long USER_ID = 1L;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(concertController)
                .setControllerAdvice(new GlobalExceptionHandler(new com.Coming.Backend.common.discord.NoOpDiscordNotifier()))
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver(), new AuthenticationPrincipalArgumentResolver())
                .setValidator(validator)
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private ConcertSummaryResponse buildSummary(Long id, String title, String artistName) {
        List<ArtistSummary> artists = artistName != null
                ? List.of(new ArtistSummary(1L, artistName, null))
                : List.of();
        return new ConcertSummaryResponse(
                id,
                "https://example.com/poster.jpg",
                artists,
                title,
                LocalDate.of(2025, 8, 1),
                LocalDate.of(2025, 8, 3),
                "올림픽공원",
                ConcertStatus.UPCOMING,
                false,
                null,
                null,
                0
        );
    }

    // -------------------------------------------------------------------------
    // GET /api/concerts
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_with_concerts_when_no_query_params_given() throws Exception {
        // given
        ConcertSummaryResponse summary = buildSummary(CONCERT_ID, "IU CONCERT", "IU");
        PageResponse<ConcertSummaryResponse> pageResponse = new PageResponse<>(List.of(summary), 0, 20, 1, 1);
        given(concertService.getConcerts(isNull(), isNull(), isNull(), isNull(), isNull(), any(Pageable.class), isNull()))
                .willReturn(pageResponse);

        // when & then
        mockMvc.perform(get("/api/concerts")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(CONCERT_ID))
                .andExpect(jsonPath("$.content[0].title").value("IU CONCERT"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1));
        verify(concertService).getConcerts(isNull(), isNull(), isNull(), isNull(), isNull(), any(Pageable.class), isNull());
    }

    @Test
    void should_pass_all_query_params_to_service_when_all_filters_given() throws Exception {
        // given
        PageResponse<ConcertSummaryResponse> emptyPage = new PageResponse<>(List.of(), 0, 20, 0, 0);
        given(concertService.getConcerts(eq("IU"), eq(List.of(ConcertStatus.UPCOMING)), eq(true), eq(true), eq(true), any(Pageable.class), isNull()))
                .willReturn(emptyPage);

        // when & then
        mockMvc.perform(get("/api/concerts")
                        .param("q", "IU")
                        .param("status", "UPCOMING")
                        .param("inCalendar", "true")
                        .param("followedOnly", "true")
                        .param("ticketOpenPending", "true")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
        verify(concertService).getConcerts(eq("IU"), eq(List.of(ConcertStatus.UPCOMING)), eq(true), eq(true), eq(true), any(Pageable.class), isNull());
    }

    @Test
    void should_return_200_with_empty_page_when_no_concerts_match_filters() throws Exception {
        // given
        PageResponse<ConcertSummaryResponse> emptyPage = new PageResponse<>(List.of(), 0, 20, 0, 0);
        given(concertService.getConcerts(eq("없는공연"), isNull(), isNull(), isNull(), isNull(), any(Pageable.class), isNull()))
                .willReturn(emptyPage);

        // when & then
        mockMvc.perform(get("/api/concerts")
                        .param("q", "없는공연")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void should_return_400_when_sort_property_is_not_allowed() throws Exception {
        // given
        // sort로 허용되지 않은 필드(예: id)가 오면 SortPropertyValidator가 INVALID_INPUT을 던진다

        // when & then
        mockMvc.perform(get("/api/concerts")
                        .param("sort", "id,desc")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.INVALID_INPUT.name()))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void should_pass_status_list_to_service_when_repeated_status_params_given() throws Exception {
        // given
        List<ConcertStatus> statuses = List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING);
        PageResponse<ConcertSummaryResponse> emptyPage = new PageResponse<>(List.of(), 0, 20, 0, 0);
        given(concertService.getConcerts(isNull(), eq(statuses), isNull(), isNull(), isNull(), any(Pageable.class), isNull()))
                .willReturn(emptyPage);

        // when & then
        mockMvc.perform(get("/api/concerts")
                        .param("status", "UPCOMING")
                        .param("status", "ONGOING")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
        verify(concertService).getConcerts(isNull(), eq(statuses), isNull(), isNull(), isNull(), any(Pageable.class), isNull());
    }

    @Test
    void should_pass_status_list_to_service_when_comma_separated_status_given() throws Exception {
        // given
        List<ConcertStatus> statuses = List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING);
        PageResponse<ConcertSummaryResponse> emptyPage = new PageResponse<>(List.of(), 0, 20, 0, 0);
        given(concertService.getConcerts(isNull(), eq(statuses), isNull(), isNull(), isNull(), any(Pageable.class), isNull()))
                .willReturn(emptyPage);

        // when & then
        mockMvc.perform(get("/api/concerts")
                        .param("status", "UPCOMING,ONGOING")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
        verify(concertService).getConcerts(isNull(), eq(statuses), isNull(), isNull(), isNull(), any(Pageable.class), isNull());
    }

    @Test
    void should_return_400_when_invalid_status_value_given() throws Exception {
        // when & then
        mockMvc.perform(get("/api/concerts")
                        .param("status", "UPCOMING")
                        .param("status", "FOO")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.INVALID_INPUT.name()))
                .andExpect(jsonPath("$.message").exists());
        verifyNoInteractions(concertService);
    }

    @Test
    void should_pass_start_date_asc_sort_to_service_when_sort_param_given() throws Exception {
        // given
        PageResponse<ConcertSummaryResponse> emptyPage = new PageResponse<>(List.of(), 0, 20, 0, 0);
        given(concertService.getConcerts(isNull(), isNull(), isNull(), isNull(), isNull(), any(Pageable.class), isNull()))
                .willReturn(emptyPage);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);

        // when
        mockMvc.perform(get("/api/concerts")
                        .param("sort", "startDate,asc")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        // then
        verify(concertService).getConcerts(isNull(), isNull(), isNull(), isNull(), isNull(), pageableCaptor.capture(), isNull());
        assertThat(pageableCaptor.getValue().getSort())
                .isEqualTo(Sort.by(Sort.Direction.ASC, "startDate"));
    }

    // -------------------------------------------------------------------------
    // 오류 응답 형식 검증
    // -------------------------------------------------------------------------

    @Test
    void should_return_404_with_error_body_when_concert_not_found() throws Exception {
        // given
        given(concertService.getConcert(eq(999L), isNull())).willThrow(new ConcertNotFoundException());

        // when & then
        mockMvc.perform(get("/api/concerts/{id}", 999L)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ErrorCode.CONCERT_NOT_FOUND.name()))
                .andExpect(jsonPath("$.message").exists());
    }

    // -------------------------------------------------------------------------
    // GET /api/concerts/ticketing
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_with_ticketing_concerts_when_no_following_param() throws Exception {
        // given
        ConcertSummaryResponse summary = buildSummary(CONCERT_ID, "IU CONCERT", "IU");
        given(concertService.getTicketingConcerts(isNull(), eq(false))).willReturn(List.of(summary));

        // when & then
        mockMvc.perform(get("/api/concerts/ticketing")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(CONCERT_ID));
    }

    @Test
    void should_return_401_with_error_body_when_following_true_and_user_not_authenticated() throws Exception {
        // when & then
        mockMvc.perform(get("/api/concerts/ticketing")
                        .param("following", "true")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ErrorCode.UNAUTHORIZED.name()))
                .andExpect(jsonPath("$.message").exists());
    }

    // -------------------------------------------------------------------------
    // PUT /api/concerts/{id}/rating
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_when_valid_score_given() throws Exception {
        // given
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(USER_ID, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));

        // when & then
        mockMvc.perform(put("/api/concerts/{id}/rating", CONCERT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 4.5}"))
                .andExpect(status().isOk());
        verify(ratingService).upsert(eq(USER_ID), eq(RatingTargetType.CONCERT), eq(CONCERT_ID), eq(BigDecimal.valueOf(4.5)));
    }

    @Test
    void should_return_400_when_score_is_out_of_range() throws Exception {
        // when & then
        mockMvc.perform(put("/api/concerts/{id}/rating", CONCERT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 5.5}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void should_return_404_when_rating_target_does_not_exist() throws Exception {
        // given
        willThrow(new RatingTargetNotFoundException())
                .given(ratingService).upsert(isNull(), eq(RatingTargetType.CONCERT), eq(999L), any(BigDecimal.class));

        // when & then
        mockMvc.perform(put("/api/concerts/{id}/rating", 999L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\": 4.5}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ErrorCode.RATING_TARGET_NOT_FOUND.name()))
                .andExpect(jsonPath("$.message").exists());
    }

    // -------------------------------------------------------------------------
    // GET /api/concerts/{id}/rating/me
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_with_my_score_when_rating_exists() throws Exception {
        // given
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(USER_ID, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        given(ratingService.getMine(eq(USER_ID), eq(RatingTargetType.CONCERT), eq(CONCERT_ID)))
                .willReturn(new RatingMeResponse(BigDecimal.valueOf(4.5)));

        // when & then
        mockMvc.perform(get("/api/concerts/{id}/rating/me", CONCERT_ID)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(4.5));
    }

    // -------------------------------------------------------------------------
    // DELETE /api/concerts/{id}/rating
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_when_rating_deleted() throws Exception {
        // given
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(USER_ID, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));

        // when & then
        mockMvc.perform(delete("/api/concerts/{id}/rating", CONCERT_ID))
                .andExpect(status().isOk());
        verify(ratingService).delete(eq(USER_ID), eq(RatingTargetType.CONCERT), eq(CONCERT_ID));
    }

    // -------------------------------------------------------------------------
    // GET /api/concerts/setlists/recent
    // -------------------------------------------------------------------------

    @Test
    void should_return_recent_setlists_with_default_size_when_size_not_given() throws Exception {
        // given
        given(concertService.getRecentSetlists(3, null)).willReturn(List.of(new RecentSetlistResponse(
                buildSummary(CONCERT_ID, "ZAZEN BOYS 내한", "ZAZEN BOYS"), 21,
                List.of(new SetlistTrackDto(1, "DANBIRA")), "https://www.setlist.fm/setlist/1.html")));

        // when & then
        mockMvc.perform(get("/api/concerts/setlists/recent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].concert.id").value(CONCERT_ID))
                .andExpect(jsonPath("$[0].trackCount").value(21))
                .andExpect(jsonPath("$[0].previewTracks[0].order").value(1))
                .andExpect(jsonPath("$[0].previewTracks[0].title").value("DANBIRA"))
                .andExpect(jsonPath("$[0].sourceUrl").value("https://www.setlist.fm/setlist/1.html"));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 10})
    void should_return_200_when_recent_setlists_size_is_on_boundary(int size) throws Exception {
        // given
        given(concertService.getRecentSetlists(size, null)).willReturn(List.of());

        // when & then
        mockMvc.perform(get("/api/concerts/setlists/recent").param("size", String.valueOf(size)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        verify(concertService).getRecentSetlists(size, null);
    }

    @Test
    void should_return_400_when_recent_setlists_size_is_not_a_number() throws Exception {
        // when & then
        mockMvc.perform(get("/api/concerts/setlists/recent").param("size", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(concertService);
    }
}
