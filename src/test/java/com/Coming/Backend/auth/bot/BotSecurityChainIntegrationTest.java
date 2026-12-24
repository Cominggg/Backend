package com.Coming.Backend.auth.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.Coming.Backend.admin.service.AdminService;
import com.Coming.Backend.auth.jwt.JwtProvider;
import com.Coming.Backend.auth.repository.UserRepository;
import com.Coming.Backend.upload.service.ImageUploadService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 실제 보안 필터 체인으로 수집 봇 허용 API 13개와 거부 API를 확인한다 (auth-policy.md "수집 봇 인증" 허용 API).
 * 권한만 보려고 컨트롤러 뒤 서비스는 mock으로 대체한다. 봇 계정은 V52가 넣은 행을 쓴다.
 */
@SpringBootTest(properties = "bot.api-key-hash=" + BotSecurityChainIntegrationTest.KEY_HASH)
class BotSecurityChainIntegrationTest {

    static final String KEY = "test-bot-key";
    // SHA-256("test-bot-key") 소문자 16진수
    static final String KEY_HASH = "dd5ed36caff0616fe2f2a06c0bb19152d07c5be12b5ae7aad0d9de51245cc2bb";

    private static final String ARTIST_UPDATE_BODY = "{\"name\":\"IU\"}";
    private static final String CONCERT_CREATE_BODY = "{\"title\":\"t\",\"startDate\":\"2027-01-01\","
            + "\"endDate\":\"2027-01-02\",\"venueName\":\"v\"}";
    private static final String CONCERT_UPDATE_BODY = "{\"title\":\"t\"}";
    private static final String ARTIST_ASSIGN_BODY = "{\"artistId\":1}";
    private static final String COLLECT_ARTIST_BODY = "{\"mbid\":\"m\"}";
    private static final String POSTER_UPLOAD_BODY =
            "{\"purpose\":\"CONCERT_POSTER\",\"contentType\":\"image/webp\",\"size\":1000}";

    private static final AtomicInteger REMOTE_ADDR_SEQUENCE = new AtomicInteger();

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private AdminService adminService;

    @MockitoBean
    private ImageUploadService imageUploadService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        setBotStatus("ACTIVE");
    }

    @AfterEach
    void tearDown() {
        setBotStatus("ACTIVE");
    }

    static Stream<Arguments> allowedApis() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/api/admin/artists?name=iu", null),
                Arguments.of(HttpMethod.GET, "/api/admin/artists/1", null),
                Arguments.of(HttpMethod.PUT, "/api/admin/artists/1", ARTIST_UPDATE_BODY),
                Arguments.of(HttpMethod.GET, "/api/admin/data/search/artists?name=iu", null),
                Arguments.of(HttpMethod.POST, "/api/admin/data/collect/artists", COLLECT_ARTIST_BODY),
                Arguments.of(HttpMethod.GET, "/api/admin/concerts/pending", null),
                Arguments.of(HttpMethod.GET, "/api/admin/concerts/excluded", null),
                Arguments.of(HttpMethod.GET, "/api/admin/concerts/1", null),
                Arguments.of(HttpMethod.POST, "/api/admin/concerts", CONCERT_CREATE_BODY),
                Arguments.of(HttpMethod.PUT, "/api/admin/concerts/1", CONCERT_UPDATE_BODY),
                Arguments.of(HttpMethod.POST, "/api/admin/concerts/1/artists", ARTIST_ASSIGN_BODY),
                Arguments.of(HttpMethod.POST, "/api/uploads", POSTER_UPLOAD_BODY),
                Arguments.of(HttpMethod.POST, "/api/uploads/1/complete", null)
        );
    }

    static Stream<Arguments> deniedApis() {
        return Stream.of(
                // 회원 관리
                Arguments.of(HttpMethod.GET, "/api/admin/users", null),
                Arguments.of(HttpMethod.POST, "/api/admin/users/1/suspension", "{}"),
                Arguments.of(HttpMethod.DELETE, "/api/admin/users/1/suspension", null),
                Arguments.of(HttpMethod.DELETE, "/api/admin/users/1", null),
                Arguments.of(HttpMethod.DELETE, "/api/admin/users/1/profile-image", null),
                // 공지·문의·신고
                Arguments.of(HttpMethod.GET, "/api/admin/notices", null),
                Arguments.of(HttpMethod.POST, "/api/admin/notices", "{}"),
                Arguments.of(HttpMethod.PATCH, "/api/admin/notices/1", "{}"),
                Arguments.of(HttpMethod.DELETE, "/api/admin/notices/1", null),
                Arguments.of(HttpMethod.GET, "/api/admin/inquiries", null),
                Arguments.of(HttpMethod.GET, "/api/admin/reports", null),
                // 공연 상태 변경·승인·거절·후보·연결 해제
                Arguments.of(HttpMethod.PUT, "/api/admin/concerts/1/state", "{}"),
                Arguments.of(HttpMethod.PUT, "/api/admin/concerts/1/approve", "{}"),
                Arguments.of(HttpMethod.PUT, "/api/admin/concerts/1/reject", null),
                Arguments.of(HttpMethod.POST, "/api/admin/concerts/1/candidates", ARTIST_ASSIGN_BODY),
                Arguments.of(HttpMethod.DELETE, "/api/admin/concerts/1/candidates/2", null),
                Arguments.of(HttpMethod.DELETE, "/api/admin/concerts/1/artists/2", null),
                // 허용 경로의 하위 경로·다른 메서드
                Arguments.of(HttpMethod.GET, "/api/admin/concerts/1/artists", null),
                Arguments.of(HttpMethod.DELETE, "/api/admin/concerts/1", null),
                Arguments.of(HttpMethod.DELETE, "/api/admin/artists/1", null),
                Arguments.of(HttpMethod.PUT, "/api/admin/artists/1/links", "{}"),
                // 그 밖의 데이터 수집
                Arguments.of(HttpMethod.GET, "/api/admin/data/search/concerts?q=a", null),
                Arguments.of(HttpMethod.POST, "/api/admin/data/collect/concerts", "{}"),
                Arguments.of(HttpMethod.POST, "/api/admin/data/collect/artists/1/releases", null),
                Arguments.of(HttpMethod.POST, "/api/admin/data/collect/concerts/1/setlist", null),
                // 회원용 인증 필요 API
                Arguments.of(HttpMethod.GET, "/api/auth/me", null),
                Arguments.of(HttpMethod.POST, "/api/auth/logout", null),
                Arguments.of(HttpMethod.GET, "/api/artists/following", null),
                Arguments.of(HttpMethod.POST, "/api/posts", "{}"),
                Arguments.of(HttpMethod.GET, "/api/me/inquiries", null),
                Arguments.of(HttpMethod.POST, "/api/inquiries", "{}")
        );
    }

    @ParameterizedTest
    @MethodSource("allowedApis")
    void should_pass_security_when_bot_calls_allowed_api(HttpMethod method, String uri, String body) throws Exception {
        // given
        MockHttpServletRequestBuilder request = build(method, uri, body).header(BotApiKeyAuthenticationFilter.HEADER, KEY);

        // when
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();

        // then
        assertThat(status).as("%s %s", method, uri).isBetween(200, 299);
    }

    @ParameterizedTest
    @MethodSource("deniedApis")
    void should_return_forbidden_when_bot_calls_api_outside_allow_list(HttpMethod method, String uri, String body)
            throws Exception {
        // given
        MockHttpServletRequestBuilder request = build(method, uri, body).header(BotApiKeyAuthenticationFilter.HEADER, KEY);

        // when
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();

        // then
        assertThat(status).as("%s %s", method, uri).isEqualTo(403);
    }

    @ParameterizedTest
    @MethodSource("bypassAttempts")
    void should_not_pass_when_bot_calls_path_variant_of_allowed_api(HttpMethod method, String uri) throws Exception {
        // given
        MockHttpServletRequestBuilder request = build(method, uri, null).header(BotApiKeyAuthenticationFilter.HEADER, KEY);

        // when
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();

        // then
        assertThat(status / 100).as("%s %s", method, uri).isNotEqualTo(2);
    }

    static Stream<Arguments> bypassAttempts() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/api/admin/concerts/pending/"),
                Arguments.of(HttpMethod.GET, "/api/Admin/concerts/pending"),
                Arguments.of(HttpMethod.PUT, "/api/admin/concerts/1%2Fstate"),
                Arguments.of(HttpMethod.HEAD, "/api/admin/users")
        );
    }

    @ParameterizedTest
    @MethodSource("allowedApis")
    void should_return_unauthorized_when_bot_key_wrong(HttpMethod method, String uri, String body) throws Exception {
        // given
        MockHttpServletRequestBuilder request = build(method, uri, body).header(BotApiKeyAuthenticationFilter.HEADER, "wrong");

        // when
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();

        // then
        assertThat(status).as("%s %s", method, uri).isEqualTo(401);
    }

    @Test
    void should_return_unauthorized_when_bot_key_missing() throws Exception {
        // given
        MockHttpServletRequestBuilder request = build(HttpMethod.GET, "/api/admin/concerts/pending", null);

        // when
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();

        // then
        assertThat(status).isEqualTo(401);
    }

    @Test
    void should_return_unauthorized_when_bot_account_suspended_even_after_suspension_period() throws Exception {
        // given
        jdbcTemplate.update("UPDATE \"user\" SET status = 'SUSPENDED', suspended_until = now() - interval '1 day' "
                + "WHERE provider = 'service' AND provider_id = 'collector-bot'");
        MockHttpServletRequestBuilder request = build(HttpMethod.GET, "/api/admin/concerts/pending", null)
                .header(BotApiKeyAuthenticationFilter.HEADER, KEY);

        // when
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();

        // then
        assertThat(status).isEqualTo(401);
    }

    @Test
    void should_allow_public_api_when_bot_calls_it() throws Exception {
        // given
        MockHttpServletRequestBuilder request = build(HttpMethod.GET, "/api/app/version?platform=ANDROID", null)
                .header(BotApiKeyAuthenticationFilter.HEADER, KEY);

        // when
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();

        // then
        assertThat(status).isEqualTo(200);
    }

    @ParameterizedTest
    @MethodSource({"allowedApis", "deniedAdminApis"})
    void should_keep_admin_access_when_admin_token_given(HttpMethod method, String uri, String body) throws Exception {
        // given
        MockHttpServletRequestBuilder request = build(method, uri, body)
                .header("Authorization", "Bearer " + jwtProvider.generateAccessToken(1L, "ADMIN"));

        // when
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();

        // then
        assertThat(status).as("%s %s", method, uri).isNotIn(401, 403);
    }

    @ParameterizedTest
    @MethodSource("allowedAdminApis")
    void should_keep_forbidden_when_user_token_calls_admin_api(HttpMethod method, String uri, String body)
            throws Exception {
        // given
        MockHttpServletRequestBuilder request = build(method, uri, body)
                .header("Authorization", "Bearer " + jwtProvider.generateAccessToken(1L, "USER"));

        // when
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();

        // then
        assertThat(status).as("%s %s", method, uri).isEqualTo(403);
    }

    @Test
    void should_keep_upload_access_when_user_token_given() throws Exception {
        // given
        MockHttpServletRequestBuilder request = build(HttpMethod.POST, "/api/uploads", POSTER_UPLOAD_BODY)
                .header("Authorization", "Bearer " + jwtProvider.generateAccessToken(1L, "USER"));

        // when
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();

        // then
        assertThat(status).isEqualTo(201);
    }

    static Stream<Arguments> allowedAdminApis() {
        return allowedApis().filter(arguments -> ((String) arguments.get()[1]).startsWith("/api/admin/"));
    }

    static Stream<Arguments> deniedAdminApis() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/api/admin/users", null),
                Arguments.of(HttpMethod.GET, "/api/admin/notices", null),
                Arguments.of(HttpMethod.PUT, "/api/admin/concerts/1/reject", null),
                Arguments.of(HttpMethod.DELETE, "/api/admin/concerts/1/artists/2", null)
        );
    }

    private MockHttpServletRequestBuilder build(HttpMethod method, String uri, String body) {
        // 요청마다 다른 IP를 써서 IP별 rate limit(20건)에 걸리지 않게 한다
        String remoteAddr = "198.51.100." + REMOTE_ADDR_SEQUENCE.incrementAndGet() % 250;
        MockHttpServletRequestBuilder builder = request(method, uri).with(servletRequest -> {
            servletRequest.setRemoteAddr(remoteAddr);
            return servletRequest;
        });
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return builder;
    }

    private void setBotStatus(String status) {
        jdbcTemplate.update("UPDATE \"user\" SET status = ?, suspended_until = NULL "
                + "WHERE provider = 'service' AND provider_id = 'collector-bot'", status);
    }
}
