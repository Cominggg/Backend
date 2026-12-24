package com.Coming.Backend.auth.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.Coming.Backend.auth.repository.UserRepository;
import com.Coming.Backend.upload.entity.ImageContentType;
import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.ImageUploadTargetType;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.service.ImageMetadataStripper;
import com.Coming.Backend.upload.service.UserUploadOpenPolicy;
import com.Coming.Backend.upload.storage.ImageStorage;
import com.Coming.Backend.upload.storage.PresignedUpload;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 수집 봇이 포스터를 올리고(시작 → 완료) 공연 등록·수정에 연결하는 흐름을 실제 보안 체인·서비스·DB로 확인한다.
 * R2와 메타데이터 제거는 mock으로 대체한다.
 */
@SpringBootTest(properties = "bot.api-key-hash=" + BotSecurityChainIntegrationTest.KEY_HASH)
class BotPosterUploadIntegrationTest {

    private static final String PUBLIC_BASE = "https://img.test/";
    private static final Long OTHER_USER_ID = 987650001L;
    private static final byte[] CONTENT = {1, 2, 3, 4};

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ImageUploadRepository imageUploadRepository;

    @MockitoBean
    private ImageStorage imageStorage;

    @MockitoBean
    private ImageMetadataStripper imageMetadataStripper;

    // 회원 사진 공개 시각(2027-01-09)이 지난 뒤에도 봇의 PROFILE·POST가 막히는지 보려고 열린 상태로 둔다
    @MockitoBean
    private UserUploadOpenPolicy userUploadOpenPolicy;

    private MockMvc mockMvc;
    private Long botId;
    private final List<Long> concertIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        botId = userRepository.findByProviderAndProviderId("service", "collector-bot").orElseThrow().getId();
        jdbcTemplate.update("UPDATE \"user\" SET status = 'ACTIVE', suspended_until = NULL WHERE id = ?", botId);
        given(userUploadOpenPolicy.isOpen()).willReturn(true);
        given(imageStorage.presignPut(anyString(), anyString(), anyLong(), any()))
                .willReturn(new PresignedUpload("https://r2.test/put", Instant.now().plusSeconds(600)));
        given(imageStorage.readUpTo(anyString(), anyLong())).willReturn(Optional.of(CONTENT));
        given(imageMetadataStripper.detect(any())).willReturn(Optional.of(ImageContentType.WEBP));
        given(imageMetadataStripper.strip(any(), any())).willReturn(CONTENT);
        given(imageStorage.publicUrl(anyString())).willAnswer(invocation -> PUBLIC_BASE + invocation.getArgument(0));
        given(imageStorage.objectKeyOf(anyString())).willAnswer(invocation -> {
            String url = invocation.getArgument(0);
            return url.startsWith(PUBLIC_BASE) ? Optional.of(url.substring(PUBLIC_BASE.length())) : Optional.empty();
        });
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM image_upload WHERE user_id IN (?, ?)", botId, OTHER_USER_ID);
        for (Long concertId : concertIds) {
            jdbcTemplate.update("DELETE FROM concert_booking_link WHERE concert_id = ?", concertId);
            jdbcTemplate.update("DELETE FROM concert WHERE id = ?", concertId);
        }
    }

    @Test
    void should_attach_bot_poster_and_save_created_by_when_bot_creates_and_updates_concert() throws Exception {
        // given
        String firstUrl = uploadPoster();

        // when: 등록
        MockHttpServletResponse created = perform(post("/api/admin/concerts"), concertBody(firstUrl));
        Long concertId = objectMapper.readTree(created.getContentAsString()).get("concertId").asLong();
        concertIds.add(concertId);

        // then
        assertThat(created.getStatus()).isEqualTo(201);
        assertThat(jdbcTemplate.queryForObject("SELECT created_by FROM concert WHERE id = ?", Long.class, concertId))
                .isEqualTo(botId);
        ImageUpload first = findByUrl(firstUrl).orElseThrow();
        assertThat(first.getStatus()).isEqualTo(ImageUploadStatus.ATTACHED);
        assertThat(first.getTargetType()).isEqualTo(ImageUploadTargetType.CONCERT_POSTER);
        assertThat(first.getTargetId()).isEqualTo(concertId);

        // when: 수정으로 포스터 교체
        String secondUrl = uploadPoster();
        MockHttpServletResponse updated = perform(put("/api/admin/concerts/" + concertId),
                "{\"posterUrl\":\"" + secondUrl + "\"}");

        // then
        assertThat(updated.getStatus()).isEqualTo(200);
        ImageUpload second = findByUrl(secondUrl).orElseThrow();
        assertThat(second.getStatus()).isEqualTo(ImageUploadStatus.ATTACHED);
        assertThat(second.getTargetId()).isEqualTo(concertId);
        assertThat(findByUrl(firstUrl).map(ImageUpload::getStatus)).isNotEqualTo(Optional.of(ImageUploadStatus.ATTACHED));
    }

    @Test
    void should_return_not_found_when_bot_completes_other_members_upload() throws Exception {
        // given
        ImageUpload other = saveOtherMemberPoster(false);

        // when
        MockHttpServletResponse response = perform(post("/api/uploads/" + other.getId() + "/complete"), null);

        // then
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(code(response)).isEqualTo("UPLOAD_NOT_FOUND");
    }

    @Test
    void should_reject_poster_when_bot_attaches_other_members_completed_upload() throws Exception {
        // given
        ImageUpload other = saveOtherMemberPoster(true);
        String otherUrl = PUBLIC_BASE + other.getObjectKey();

        // when
        MockHttpServletResponse response = perform(post("/api/admin/concerts"), concertBody(otherUrl));

        // then
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(code(response)).isEqualTo("CONCERT_POSTER_INVALID");
        assertThat(imageUploadRepository.findById(other.getId()).orElseThrow().getStatus())
                .isEqualTo(ImageUploadStatus.COMPLETED);
    }

    @ParameterizedTest
    @EnumSource(value = UploadPurpose.class, names = {"NOTICE", "PROFILE", "POST"})
    void should_return_forbidden_when_bot_starts_upload_other_than_concert_poster(UploadPurpose purpose)
            throws Exception {
        // given
        String body = "{\"purpose\":\"" + purpose + "\",\"contentType\":\"image/webp\",\"size\":1000}";

        // when
        MockHttpServletResponse response = perform(post("/api/uploads"), body);

        // then
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(code(response)).isEqualTo("FORBIDDEN");
    }

    /** 봇으로 포스터 업로드를 시작·완료하고 공개 URL을 돌려준다. */
    private String uploadPoster() throws Exception {
        MockHttpServletResponse started = perform(post("/api/uploads"),
                "{\"purpose\":\"CONCERT_POSTER\",\"contentType\":\"image/webp\",\"size\":4}");
        assertThat(started.getStatus()).isEqualTo(201);
        long uploadId = objectMapper.readTree(started.getContentAsString()).get("uploadId").asLong();

        MockHttpServletResponse completed = perform(post("/api/uploads/" + uploadId + "/complete"), null);
        assertThat(completed.getStatus()).isEqualTo(200);
        return objectMapper.readTree(completed.getContentAsString()).get("url").asString();
    }

    private ImageUpload saveOtherMemberPoster(boolean completed) {
        String objectKey = "concerts/posters/2026/12/" + UUID.randomUUID() + ".webp";
        ImageUpload upload = imageUploadRepository.save(
                ImageUpload.pending(OTHER_USER_ID, UploadPurpose.CONCERT_POSTER, objectKey, "image/webp"));
        if (completed) {
            imageUploadRepository.markCompleted(upload.getId(), CONTENT.length, LocalDateTime.now());
        }
        return upload;
    }

    private Optional<ImageUpload> findByUrl(String url) {
        return imageUploadRepository.findByObjectKey(url.substring(PUBLIC_BASE.length()));
    }

    private String concertBody(String posterUrl) {
        return "{\"title\":\"bot-" + UUID.randomUUID() + "\",\"startDate\":\"2027-03-01\",\"endDate\":\"2027-03-02\","
                + "\"venueName\":\"v\",\"posterUrl\":\"" + posterUrl + "\"}";
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder builder, String body) throws Exception {
        builder.header(BotApiKeyAuthenticationFilter.HEADER, BotSecurityChainIntegrationTest.KEY)
                .with(request -> {
                    request.setRemoteAddr("198.51.100." + (int) (Math.random() * 250));
                    return request;
                });
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(builder).andReturn().getResponse();
    }

    private String code(MockHttpServletResponse response) throws Exception {
        JsonNode node = objectMapper.readTree(response.getContentAsString());
        return node.get("code").asString();
    }
}
