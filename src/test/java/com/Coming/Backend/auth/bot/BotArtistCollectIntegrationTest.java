package com.Coming.Backend.auth.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.Coming.Backend.admin.client.DataPipelineClient;
import com.Coming.Backend.admin.dto.PipelineArtistCollectResult;
import com.Coming.Backend.admin.repository.ArtistCollectLockRepository;
import com.Coming.Backend.artist.entity.Artist;
import com.Coming.Backend.artist.repository.ArtistRepository;
import com.Coming.Backend.auth.jwt.JwtProvider;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
 * 수집 봇의 아티스트 수집 요청을 실제 보안 체인·서비스·DB·잠금(Redis)으로 확인한다. Data 파이프라인만 mock으로 대체한다.
 */
@SpringBootTest(properties = "bot.api-key-hash=" + BotSecurityChainIntegrationTest.KEY_HASH)
class BotArtistCollectIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ArtistRepository artistRepository;

    @Autowired
    private ArtistCollectLockRepository artistCollectLockRepository;

    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private DataPipelineClient dataPipelineClient;

    private MockMvc mockMvc;
    private String mbid;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        jdbcTemplate.update("UPDATE \"user\" SET status = 'ACTIVE', suspended_until = NULL "
                + "WHERE provider = 'service' AND provider_id = 'collector-bot'");
        mbid = UUID.randomUUID().toString();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM artist WHERE mbid = ?", mbid);
    }

    @Test
    void should_return_already_exists_without_calling_data_when_bot_requests_existing_mbid() throws Exception {
        // given
        Artist artist = artistRepository.save(Artist.builder().mbid(mbid).name("IU").sortName("IU").build());

        // when
        MockHttpServletResponse response = perform(bot());

        // then
        assertThat(response.getStatus()).isEqualTo(200);
        JsonNode body = objectMapper.readTree(response.getContentAsString());
        assertThat(body.get("success").asBoolean()).isFalse();
        assertThat(body.get("reason").asString()).isEqualTo("already_exists");
        assertThat(body.get("artistId").asLong()).isEqualTo(artist.getId());
        assertThat(body.get("mbid").asString()).isEqualTo(mbid);
        assertThat(body.get("name").asString()).isEqualTo("IU");
        assertThat(body.get("imageUrl").isNull()).isTrue();
        assertThat(body.get("aliases").isNull()).isTrue();
        verify(dataPipelineClient, never()).collectArtist(any());
        assertThat(artistRepository.findByMbid(mbid)).get().extracting(Artist::getName, Artist::getSortName)
                .containsExactly("IU", "IU");
    }

    @Test
    void should_call_data_when_bot_requests_new_mbid() throws Exception {
        // given
        given(dataPipelineClient.collectArtist(mbid))
                .willReturn(new PipelineArtistCollectResult(true, 1L, mbid, "IU", null, List.of(), null));

        // when
        MockHttpServletResponse response = perform(bot());

        // then
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(objectMapper.readTree(response.getContentAsString()).get("success").asBoolean()).isTrue();
        verify(dataPipelineClient).collectArtist(mbid);
    }

    @Test
    void should_call_data_when_admin_requests_existing_mbid() throws Exception {
        // given
        artistRepository.save(Artist.builder().mbid(mbid).name("IU").build());
        given(dataPipelineClient.collectArtist(mbid))
                .willReturn(new PipelineArtistCollectResult(true, 1L, mbid, "IU", null, List.of(), null));

        // when
        MockHttpServletResponse response = perform(post("/api/admin/data/collect/artists")
                .header("Authorization", "Bearer " + jwtProvider.generateAccessToken(1L, "ADMIN")));

        // then
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(objectMapper.readTree(response.getContentAsString()).get("success").asBoolean()).isTrue();
        verify(dataPipelineClient).collectArtist(mbid);
    }

    @Test
    void should_return_conflict_when_bot_requests_mbid_locked_by_another_request() throws Exception {
        // given
        artistRepository.save(Artist.builder().mbid(mbid).name("IU").build());
        String lockToken = artistCollectLockRepository.tryLock(mbid);

        try {
            // when
            MockHttpServletResponse response = perform(bot());

            // then
            assertThat(response.getStatus()).isEqualTo(409);
            assertThat(objectMapper.readTree(response.getContentAsString()).get("code").asString())
                    .isEqualTo("PIPELINE_CONFLICT");
            verify(dataPipelineClient, never()).collectArtist(any());
        } finally {
            artistCollectLockRepository.unlock(mbid, lockToken);
        }
    }

    private MockHttpServletRequestBuilder bot() {
        return post("/api/admin/data/collect/artists")
                .header(BotApiKeyAuthenticationFilter.HEADER, BotSecurityChainIntegrationTest.KEY);
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder builder) throws Exception {
        // 요청마다 다른 IP를 써서 IP별 rate limit에 걸리지 않게 한다
        builder.contentType(MediaType.APPLICATION_JSON)
                .content("{\"mbid\":\"" + mbid + "\"}")
                .with(request -> {
                    request.setRemoteAddr("198.51.100." + (int) (Math.random() * 250));
                    return request;
                });
        return mockMvc.perform(builder).andReturn().getResponse();
    }
}
