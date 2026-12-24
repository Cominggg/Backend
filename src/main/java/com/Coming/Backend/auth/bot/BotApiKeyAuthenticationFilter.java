package com.Coming.Backend.auth.bot;

import com.Coming.Backend.auth.entity.UserStatus;
import com.Coming.Backend.auth.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 수집 봇 인증 (auth-policy.md "수집 봇 인증"). X-Bot-Key의 SHA-256을 BOT_API_KEY_HASH와 상수 시간으로 비교하고,
 * 봇 계정이 ACTIVE면 봇 계정 회원 번호와 ROLE_BOT으로 인증한다. 실패하면 인증 없이 통과시켜 비로그인 요청으로 처리한다.
 * 키 원문과 해시는 로그에 남기지 않는다.
 */
@Slf4j
public class BotApiKeyAuthenticationFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Bot-Key";
    public static final String ROLE_BOT = "ROLE_BOT";
    public static final String BOT_PROVIDER = "service";
    public static final String BOT_PROVIDER_ID = "collector-bot";

    private static final String MDC_USER_ID_KEY = "userId";
    private static final SimpleGrantedAuthority BOT_AUTHORITY = new SimpleGrantedAuthority(ROLE_BOT);

    private final UserRepository userRepository;
    /** null이면 봇 인증이 꺼진 상태다. */
    private final byte[] expectedHash;

    public BotApiKeyAuthenticationFilter(UserRepository userRepository, String apiKeyHash) {
        this.userRepository = userRepository;
        this.expectedHash = parseHash(apiKeyHash);
    }

    public static boolean isBot(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().contains(BOT_AUTHORITY);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String key = request.getHeader(HEADER);
        // Authorization과 함께 보내면 봇 인증을 하지 않는다 (JWT 인증 결과를 덮어쓰지 않도록)
        if (expectedHash != null && StringUtils.hasText(key) && request.getHeader("Authorization") == null
                && MessageDigest.isEqual(sha256(key), expectedHash)) {
            authenticateBot();
        }
        filterChain.doFilter(request, response);
    }

    private void authenticateBot() {
        userRepository.findByProviderAndProviderId(BOT_PROVIDER, BOT_PROVIDER_ID)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .ifPresentOrElse(user -> {
                    SecurityContextHolder.getContext().setAuthentication(
                            new UsernamePasswordAuthenticationToken(user.getId(), null, List.of(BOT_AUTHORITY)));
                    MDC.put(MDC_USER_ID_KEY, user.getId().toString());
                }, () -> log.warn("수집 봇 계정이 없거나 ACTIVE가 아님 — 봇 인증 거부"));
    }

    private static byte[] parseHash(String apiKeyHash) {
        if (!StringUtils.hasText(apiKeyHash)) {
            log.info("BOT_API_KEY_HASH 미설정 — 수집 봇 인증 꺼짐");
            return null;
        }
        String hash = apiKeyHash.trim();
        if (hash.length() != 64 || !hash.equals(hash.toLowerCase())) {
            log.warn("BOT_API_KEY_HASH 형식 오류(SHA-256 소문자 16진수 64자 아님) — 수집 봇 인증 꺼짐");
            return null;
        }
        try {
            return HexFormat.of().parseHex(hash);
        } catch (IllegalArgumentException e) {
            log.warn("BOT_API_KEY_HASH 형식 오류(16진수 아님) — 수집 봇 인증 꺼짐");
            return null;
        }
    }

    private static byte[] sha256(String key) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
