package com.Coming.Backend.auth.controller;

import com.Coming.Backend.auth.dto.AppLogoutRequest;
import com.Coming.Backend.auth.dto.AppRefreshRequest;
import com.Coming.Backend.auth.dto.MarketingUpdateRequest;
import com.Coming.Backend.auth.dto.MeResponse;
import com.Coming.Backend.auth.dto.ProfileImageUpdateRequest;
import com.Coming.Backend.auth.dto.NicknameCheckResponse;
import com.Coming.Backend.auth.dto.RegisterRequest;
import com.Coming.Backend.auth.dto.TokenPair;
import com.Coming.Backend.auth.dto.TokenResponse;
import com.Coming.Backend.auth.service.AuthService;
import com.Coming.Backend.common.exception.InvalidInputException;
import org.springframework.beans.factory.annotation.Value;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Set<String> ALLOWED_PROVIDERS = Set.of("google", "kakao");

    @Value("${jwt.refresh-token-expiry}")
    private long refreshTokenExpiry;

    @Value("${app.cookie.secure:true}")
    private boolean cookieSecure;

    private final AuthService authService;

    @Operation(summary = "소셜 로그인 페이지로 리다이렉트")
    @ApiResponse(responseCode = "400", description = "지원하지 않는 provider")
    @GetMapping("/login/{provider}")
    public ResponseEntity<Void> login(@PathVariable String provider) {
        if (!ALLOWED_PROVIDERS.contains(provider)) {
            throw new InvalidInputException();
        }
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create("/oauth2/authorization/" + provider))
                .build();
    }

    @Operation(summary = "앱 Access Token 재발급")
    @ApiResponse(responseCode = "401", description = "Refresh Token 만료 또는 유효하지 않음")
    @PostMapping("/app/refresh")
    public ResponseEntity<TokenPair> refreshForApp(@Valid @RequestBody AppRefreshRequest request) {
        return ResponseEntity.ok(authService.refreshToken(request.refreshToken()));
    }

    @Operation(summary = "앱 로그아웃")
    @PostMapping("/app/logout")
    public ResponseEntity<Void> logoutForApp(
            @RequestHeader("Authorization") String authorizationHeader,
            @AuthenticationPrincipal Long userId,
            @RequestBody(required = false) AppLogoutRequest request) {
        String refreshToken = request == null ? null : request.refreshToken();
        authService.logout(authorizationHeader.substring(BEARER_PREFIX.length()), userId, refreshToken);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Access Token 재발급")
    @ApiResponse(responseCode = "401", description = "Refresh Token 만료 또는 유효하지 않음")
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(
            @CookieValue(name = "refreshToken", required = false) String refreshToken,
            HttpServletResponse response) {
        TokenPair tokenPair = authService.refreshToken(refreshToken);
        addRefreshTokenCookie(response, tokenPair.refreshToken());
        return ResponseEntity.ok(new TokenResponse(tokenPair.accessToken()));
    }

    @Operation(summary = "로그아웃")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestHeader("Authorization") String authorizationHeader,
            @AuthenticationPrincipal Long userId,
            @CookieValue(name = "refreshToken", required = false) String refreshToken,
            HttpServletResponse response) {
        authService.logout(authorizationHeader.substring(BEARER_PREFIX.length()), userId, refreshToken);
        deleteRefreshTokenCookie(response);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "회원 탈퇴")
    @DeleteMapping("/withdraw")
    public ResponseEntity<Void> withdraw(
            @RequestHeader("Authorization") String authorizationHeader,
            @AuthenticationPrincipal Long userId,
            HttpServletResponse response) {
        authService.withdraw(authorizationHeader.substring(BEARER_PREFIX.length()), userId);
        deleteRefreshTokenCookie(response);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "내 프로필 조회")
    @GetMapping("/me")
    public ResponseEntity<MeResponse> getMe(@AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(authService.getMe(userId));
    }

    @Operation(summary = "내 프로필 수정")
    @ApiResponse(responseCode = "400", description = "NICKNAME_REQUIRED, NICKNAME_TOO_LONG")
    @ApiResponse(responseCode = "409", description = "NICKNAME_DUPLICATE")
    @PutMapping("/me")
    public ResponseEntity<MeResponse> updateMe(
            @AuthenticationPrincipal Long userId,
            @RequestParam(required = false) String nickname) {
        return ResponseEntity.ok(authService.updateMe(userId, nickname));
    }

    @Operation(summary = "프로필 사진 등록·변경")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT · PROFILE_IMAGE_INVALID")
    @ApiResponse(responseCode = "403", description = "FORBIDDEN(가입 미완료) · USER_SUSPENDED")
    @ApiResponse(responseCode = "404", description = "USER_NOT_FOUND")
    @PutMapping("/me/profile-image")
    public ResponseEntity<MeResponse> updateProfileImage(
            @AuthenticationPrincipal Long userId,
            @Valid @RequestBody ProfileImageUpdateRequest request) {
        return ResponseEntity.ok(authService.updateProfileImage(userId, request.imageUrl()));
    }

    @Operation(summary = "프로필 사진 삭제")
    @ApiResponse(responseCode = "404", description = "USER_NOT_FOUND")
    @DeleteMapping("/me/profile-image")
    public ResponseEntity<MeResponse> deleteProfileImage(@AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(authService.deleteProfileImage(userId));
    }

    @Operation(summary = "회원가입 완료")
    @ApiResponse(responseCode = "400", description = "필수 약관 미동의 또는 닉네임 20자 초과")
    @ApiResponse(responseCode = "409", description = "닉네임 중복")
    @PostMapping("/register")
    public ResponseEntity<TokenResponse> register(
            @AuthenticationPrincipal Long userId,
            @Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.ok(authService.register(userId, request));
    }

    @Operation(summary = "마케팅 수신 동의 변경")
    @PatchMapping("/me/marketing")
    public ResponseEntity<Void> updateMarketing(
            @AuthenticationPrincipal Long userId,
            @RequestBody MarketingUpdateRequest request) {
        authService.updateMarketing(userId, request);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "닉네임 중복 검사")
    @GetMapping("/check-nickname")
    public ResponseEntity<NicknameCheckResponse> checkNickname(@RequestParam String nickname) {
        return ResponseEntity.ok(authService.checkNickname(nickname));
    }

    private void addRefreshTokenCookie(HttpServletResponse response, String refreshToken) {
        ResponseCookie cookie = ResponseCookie.from("refreshToken", refreshToken)
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/")
                .maxAge(refreshTokenExpiry / 1000)
                .sameSite("Strict")
                .build();
        response.setHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void deleteRefreshTokenCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from("refreshToken", "")
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/")
                .maxAge(0)
                .sameSite("Strict")
                .build();
        response.setHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
