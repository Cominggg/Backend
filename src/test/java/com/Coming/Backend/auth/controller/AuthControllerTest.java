package com.Coming.Backend.auth.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Coming.Backend.auth.dto.AppLogoutRequest;
import com.Coming.Backend.auth.dto.AppRefreshRequest;
import com.Coming.Backend.auth.dto.MarketingUpdateRequest;
import com.Coming.Backend.auth.dto.MeResponse;
import com.Coming.Backend.auth.dto.ProfileImageUpdateRequest;
import com.Coming.Backend.auth.exception.ProfileImageInvalidException;
import com.Coming.Backend.auth.dto.NicknameCheckResponse;
import com.Coming.Backend.auth.dto.RegisterRequest;
import com.Coming.Backend.auth.dto.TokenPair;
import com.Coming.Backend.auth.dto.TokenResponse;
import com.Coming.Backend.auth.exception.NicknameDuplicateException;
import com.Coming.Backend.auth.exception.TermsNotAgreedException;
import com.Coming.Backend.auth.service.AuthService;
import com.Coming.Backend.common.exception.ErrorCode;
import com.Coming.Backend.common.exception.GlobalExceptionHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private MockMvc mockMvc;

    @Mock
    private AuthService authService;

    @InjectMocks
    private AuthController authController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final Long USER_ID = 1L;
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 9, 8, 10, 0);
    private static final String ACCESS_TOKEN = "new-access-token";

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(authController)
                .setControllerAdvice(new GlobalExceptionHandler(new com.Coming.Backend.common.discord.NoOpDiscordNotifier()))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        USER_ID, null,
                        List.of(new SimpleGrantedAuthority("ROLE_PENDING"))
                )
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // -------------------------------------------------------------------------
    // GET /api/auth/me
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_with_agreed_marketing_field_when_get_me() throws Exception {
        // given
        given(authService.getMe(USER_ID)).willReturn(new MeResponse(USER_ID, "테스터", 1993, "USER", true, null, false, "google", CREATED_AT));

        // when & then
        mockMvc.perform(get("/api/auth/me").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(USER_ID))
                .andExpect(jsonPath("$.agreedMarketing").value(true))
                .andExpect(jsonPath("$.provider").value("google"))
                .andExpect(jsonPath("$.createdAt").value("2026-09-08T10:00:00"));
    }

    // -------------------------------------------------------------------------
    // PUT·DELETE /api/auth/me/profile-image
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_with_profile_image_url_when_update_profile_image() throws Exception {
        // given
        String url = "https://img.comingg.com/profiles/2026/12/a.webp";
        given(authService.updateProfileImage(USER_ID, url))
                .willReturn(new MeResponse(USER_ID, "테스터", 1993, "USER", true, url, true, "google", CREATED_AT));

        // when & then
        mockMvc.perform(put("/api/auth/me/profile-image")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ProfileImageUpdateRequest(url))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").value(url))
                .andExpect(jsonPath("$.imageUploadEnabled").value(true));
    }

    @Test
    void should_return_400_when_profile_image_url_is_blank() throws Exception {
        // when & then
        mockMvc.perform(put("/api/auth/me/profile-image")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageUrl\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(authService);
    }

    @Test
    void should_return_400_when_profile_image_upload_unusable() throws Exception {
        // given
        given(authService.updateProfileImage(eq(USER_ID), any())).willThrow(new ProfileImageInvalidException());

        // when & then
        mockMvc.perform(put("/api/auth/me/profile-image")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ProfileImageUpdateRequest("https://evil.example/a.webp"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PROFILE_IMAGE_INVALID"));
    }

    @Test
    void should_return_200_with_null_profile_image_url_when_delete_profile_image() throws Exception {
        // given
        given(authService.deleteProfileImage(USER_ID))
                .willReturn(new MeResponse(USER_ID, "테스터", 1993, "USER", true, null, false, "google", CREATED_AT));

        // when & then
        mockMvc.perform(delete("/api/auth/me/profile-image"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").doesNotExist());
    }

    // -------------------------------------------------------------------------
    // PATCH /api/auth/me/marketing
    // -------------------------------------------------------------------------

    @Test
    void should_return_204_when_update_marketing() throws Exception {
        // given
        willDoNothing().given(authService).updateMarketing(eq(USER_ID), any(MarketingUpdateRequest.class));

        // when & then
        mockMvc.perform(patch("/api/auth/me/marketing")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MarketingUpdateRequest(true))))
                .andExpect(status().isNoContent());
    }

    // -------------------------------------------------------------------------
    // POST /api/auth/register
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_with_access_token_when_registration_is_valid() throws Exception {
        // given
        RegisterRequest request = new RegisterRequest("IU", 1993, true, true, false);
        given(authService.register(eq(USER_ID), any(RegisterRequest.class)))
                .willReturn(new TokenResponse(ACCESS_TOKEN));

        // when & then
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value(ACCESS_TOKEN));
    }

    @Test
    void should_return_400_when_terms_not_agreed() throws Exception {
        // given
        RegisterRequest request = new RegisterRequest("IU", 1993, false, true, false);
        given(authService.register(eq(USER_ID), any(RegisterRequest.class)))
                .willThrow(new TermsNotAgreedException());

        // when & then
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.TERMS_NOT_AGREED.name()))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void should_return_409_when_nickname_is_duplicate() throws Exception {
        // given
        RegisterRequest request = new RegisterRequest("IU", 1993, true, true, false);
        given(authService.register(eq(USER_ID), any(RegisterRequest.class)))
                .willThrow(new NicknameDuplicateException());

        // when & then
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ErrorCode.NICKNAME_DUPLICATE.name()))
                .andExpect(jsonPath("$.message").exists());
    }

    // -------------------------------------------------------------------------
    // GET /api/auth/check-nickname
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_with_available_true_when_nickname_is_not_taken() throws Exception {
        // given
        given(authService.checkNickname("IU")).willReturn(new NicknameCheckResponse(true));

        // when & then
        mockMvc.perform(get("/api/auth/check-nickname")
                        .param("nickname", "IU")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));
    }

    @Test
    void should_return_200_with_available_false_when_nickname_is_taken() throws Exception {
        // given
        given(authService.checkNickname("IU")).willReturn(new NicknameCheckResponse(false));

        // when & then
        mockMvc.perform(get("/api/auth/check-nickname")
                        .param("nickname", "IU")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));
    }

    // -------------------------------------------------------------------------
    // POST /api/auth/logout
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_and_pass_refresh_token_when_logout_with_cookie() throws Exception {
        // given
        String refreshToken = "refresh-token-value";

        // when & then
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .cookie(new Cookie("refreshToken", refreshToken)))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
        verify(authService).logout(ACCESS_TOKEN, USER_ID, refreshToken);
    }

    @Test
    void should_return_200_when_logout_without_refresh_token_cookie() throws Exception {
        // given — Refresh Token 쿠키 없음

        // when & then
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk());
        verify(authService).logout(ACCESS_TOKEN, USER_ID, null);
    }

    @Test
    void should_issueNonSecureCookie_when_cookieSecureDisabled() throws Exception {
        // given — 로컬(http) 환경: app.cookie.secure=false
        ReflectionTestUtils.setField(authController, "cookieSecure", false);
        given(authService.refreshToken("refresh-token-value"))
                .willReturn(new TokenPair(ACCESS_TOKEN, "new-refresh-token"));

        // when & then
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("refreshToken", "refresh-token-value")))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", containsString("new-refresh-token")))
                .andExpect(header().string("Set-Cookie", not(containsString("Secure"))));
    }

    @Test
    void should_issueSecureCookie_when_cookieSecureEnabled() throws Exception {
        // given
        ReflectionTestUtils.setField(authController, "cookieSecure", true);
        given(authService.refreshToken("refresh-token-value"))
                .willReturn(new TokenPair(ACCESS_TOKEN, "new-refresh-token"));

        // when & then
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("refreshToken", "refresh-token-value")))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", containsString("Secure")));
    }

    // -------------------------------------------------------------------------
    // POST /api/auth/app/refresh
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_with_token_pair_in_body_and_no_cookie_when_app_refresh() throws Exception {
        // given
        given(authService.refreshToken("refresh-token-value"))
                .willReturn(new TokenPair(ACCESS_TOKEN, "new-refresh-token"));

        // when & then
        mockMvc.perform(post("/api/auth/app/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AppRefreshRequest("refresh-token-value"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value(ACCESS_TOKEN))
                .andExpect(jsonPath("$.refreshToken").value("new-refresh-token"))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void should_return_400_when_app_refresh_token_is_blank() throws Exception {
        // given
        AppRefreshRequest request = new AppRefreshRequest("");

        // when & then
        mockMvc.perform(post("/api/auth/app/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.INVALID_INPUT.name()));
        verifyNoInteractions(authService);
    }

    // -------------------------------------------------------------------------
    // POST /api/auth/app/logout
    // -------------------------------------------------------------------------

    @Test
    void should_logout_with_body_refresh_token_and_no_cookie_when_app_logout() throws Exception {
        // given
        String refreshToken = "refresh-token-value";

        // when & then
        mockMvc.perform(post("/api/auth/app/logout")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AppLogoutRequest(refreshToken))))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie"));
        verify(authService).logout(ACCESS_TOKEN, USER_ID, refreshToken);
    }

    @Test
    void should_logout_with_null_refresh_token_when_app_logout_without_body() throws Exception {
        // given — 요청 본문 없음

        // when & then
        mockMvc.perform(post("/api/auth/app/logout")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie"));
        verify(authService).logout(ACCESS_TOKEN, USER_ID, null);
    }
}
