package com.Coming.Backend.auth.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.Coming.Backend.auth.entity.User;
import com.Coming.Backend.auth.entity.UserRole;
import com.Coming.Backend.auth.entity.UserStatus;
import com.Coming.Backend.auth.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class BotApiKeyAuthenticationFilterTest {

    private static final String KEY = "test-bot-key";
    // SHA-256("test-bot-key") 소문자 16진수
    static final String KEY_HASH = "dd5ed36caff0616fe2f2a06c0bb19152d07c5be12b5ae7aad0d9de51245cc2bb";
    private static final Long BOT_ID = 77L;

    @Mock
    private UserRepository userRepository;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private MockFilterChain filterChain;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
        filterChain = new MockFilterChain();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void should_authenticate_with_role_bot_when_valid_key_and_active_bot_account() throws Exception {
        // given
        request.addHeader(BotApiKeyAuthenticationFilter.HEADER, KEY);
        givenBotAccount(UserStatus.ACTIVE, null);

        // when
        filter(KEY_HASH).doFilter(request, response, filterChain);

        // then
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication.getPrincipal()).isEqualTo(BOT_ID);
        assertThat(authentication.getAuthorities()).extracting("authority").containsExactly("ROLE_BOT");
        assertThat(BotApiKeyAuthenticationFilter.isBot(authentication)).isTrue();
        assertThat(filterChain.getRequest()).isNotNull();
    }

    @Test
    void should_not_authenticate_when_key_is_wrong() throws Exception {
        // given
        request.addHeader(BotApiKeyAuthenticationFilter.HEADER, "wrong-key");

        // when
        filter(KEY_HASH).doFilter(request, response, filterChain);

        // then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(userRepository);
        assertThat(filterChain.getRequest()).isNotNull();
    }

    @Test
    void should_not_authenticate_when_key_header_missing() throws Exception {
        // given: 헤더 없음

        // when
        filter(KEY_HASH).doFilter(request, response, filterChain);

        // then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(userRepository);
    }

    @Test
    void should_not_authenticate_when_bot_account_suspended() throws Exception {
        // given
        request.addHeader(BotApiKeyAuthenticationFilter.HEADER, KEY);
        givenBotAccount(UserStatus.SUSPENDED, LocalDateTime.now().plusDays(7));

        // when
        filter(KEY_HASH).doFilter(request, response, filterChain);

        // then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void should_not_authenticate_when_bot_suspension_expired_but_not_lifted() throws Exception {
        // given
        request.addHeader(BotApiKeyAuthenticationFilter.HEADER, KEY);
        givenBotAccount(UserStatus.SUSPENDED, LocalDateTime.now().minusDays(1));

        // when
        filter(KEY_HASH).doFilter(request, response, filterChain);

        // then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void should_not_authenticate_when_bot_account_missing() throws Exception {
        // given
        request.addHeader(BotApiKeyAuthenticationFilter.HEADER, KEY);
        given(userRepository.findByProviderAndProviderId("service", "collector-bot")).willReturn(Optional.empty());

        // when
        filter(KEY_HASH).doFilter(request, response, filterChain);

        // then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "abc", "DD5ED36CAFF0616FE2F2A06C0BB19152D07C5BE12B5AE7AAD0D9DE51245CC2BB",
            "zz5ed36caff0616fe2f2a06c0bb19152d07c5be12b5ae7aad0d9de51245cc2bb"})
    void should_disable_bot_auth_when_hash_env_blank_or_malformed(String hash) throws Exception {
        // given
        request.addHeader(BotApiKeyAuthenticationFilter.HEADER, KEY);

        // when
        filter(hash).doFilter(request, response, filterChain);

        // then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(userRepository);
        assertThat(filterChain.getRequest()).isNotNull();
    }

    @Test
    void should_not_authenticate_bot_when_authorization_header_also_sent() throws Exception {
        // given
        request.addHeader(BotApiKeyAuthenticationFilter.HEADER, KEY);
        request.addHeader("Authorization", "Bearer some.jwt.token");

        // when
        filter(KEY_HASH).doFilter(request, response, filterChain);

        // then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(userRepository);
    }

    @Test
    void should_return_false_when_authentication_null_or_not_bot() {
        // given & when & then
        assertThat(BotApiKeyAuthenticationFilter.isBot(null)).isFalse();
    }

    private BotApiKeyAuthenticationFilter filter(String hash) {
        return new BotApiKeyAuthenticationFilter(userRepository, hash);
    }

    private void givenBotAccount(UserStatus status, LocalDateTime suspendedUntil) {
        User bot = User.builder()
                .id(BOT_ID)
                .provider("service")
                .providerId("collector-bot")
                .role(UserRole.USER)
                .status(status)
                .suspendedUntil(suspendedUntil)
                .build();
        given(userRepository.findByProviderAndProviderId("service", "collector-bot")).willReturn(Optional.of(bot));
    }
}
