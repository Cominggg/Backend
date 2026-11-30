package com.Coming.Backend.auth.oauth2;

import com.Coming.Backend.auth.exception.RejoinRestrictedException;
import com.Coming.Backend.auth.exception.UserSuspendedException;
import com.Coming.Backend.common.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Slf4j
@Component
public class OAuth2FailureHandler extends SimpleUrlAuthenticationFailureHandler {

    /** JSON 응답(UserSuspendedErrorResponse·RejoinRestrictedErrorResponse)과 같은 오프셋 없는 KST 형식 */
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    @Value("${app.oauth2.redirect-base-uri}")
    private String redirectBaseUri;

    /**
     * 실패 사유를 error 쿼리로 담아 프론트 콜백으로 리다이렉트한다.
     * 정지 회원이면 suspendedUntil(영구 정지면 생략)·reason을, 재가입 제한이면 rejoinAvailableAt을 함께 붙인다.
     */
    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        log.warn("OAuth2 로그인 실패: {}", exception.getMessage());

        UriComponentsBuilder redirect = UriComponentsBuilder.fromUriString(redirectBaseUri);
        Throwable cause = exception.getCause();
        if (hasErrorCode(exception, ErrorCode.USER_SUSPENDED)) {
            redirect.queryParam("error", ErrorCode.USER_SUSPENDED.name());
            if (cause instanceof UserSuspendedException suspended) {
                if (suspended.getSuspendedUntil() != null) {
                    redirect.queryParam("suspendedUntil", suspended.getSuspendedUntil().format(DATE_TIME_FORMAT));
                }
                redirect.queryParam("reason", suspended.getReason());
            }
        } else if (cause instanceof RejoinRestrictedException restricted
                && hasErrorCode(exception, ErrorCode.REJOIN_RESTRICTED)) {
            redirect.queryParam("error", ErrorCode.REJOIN_RESTRICTED.name());
            redirect.queryParam("rejoinAvailableAt", restricted.getRejoinAvailableAt().format(DATE_TIME_FORMAT));
        } else {
            redirect.queryParam("error", "OAUTH2_FAILED");
        }

        response.sendRedirect(redirect.encode().build().toUriString());
    }

    private boolean hasErrorCode(AuthenticationException exception, ErrorCode errorCode) {
        return exception instanceof OAuth2AuthenticationException oAuth2Ex
                && oAuth2Ex.getError() != null
                && errorCode.name().equals(oAuth2Ex.getError().getErrorCode());
    }
}
