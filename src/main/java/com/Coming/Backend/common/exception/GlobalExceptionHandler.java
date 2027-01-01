package com.Coming.Backend.common.exception;

import com.Coming.Backend.auth.exception.RejoinRestrictedException;
import com.Coming.Backend.auth.exception.UserSuspendedException;
import com.Coming.Backend.common.discord.DiscordNotifier;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Set;

@Slf4j
@RequiredArgsConstructor
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Set<ErrorCode> ALERTABLE_4XX = Set.of(
            ErrorCode.USER_SUSPENDED
    );

    private final DiscordNotifier discordNotifier;

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(BusinessException e, HttpServletRequest request) {
        ErrorCode errorCode = e.getErrorCode();
        log.warn("BusinessException — code: {}, message: {}", errorCode.name(), errorCode.getMessage());
        if (ALERTABLE_4XX.contains(errorCode)) {
            discordNotifier.notifyFourXx(request, errorCode);
        }
        return ResponseEntity.status(errorCode.getStatus()).body(ErrorResponse.of(errorCode));
    }

    /**
     * 정지 회원 응답에는 클라이언트가 안내 화면을 그릴 수 있도록 정지 만료 시각과 사유를 함께 내려준다.
     */
    @ExceptionHandler(UserSuspendedException.class)
    public ResponseEntity<UserSuspendedErrorResponse> handleUserSuspended(UserSuspendedException e,
            HttpServletRequest request) {
        return respondWithAlert(e, request, UserSuspendedErrorResponse.of(e));
    }

    /**
     * 재가입 제한 응답에는 클라이언트가 다시 가입할 수 있는 시점을 안내할 수 있도록 보관 만료 시각을 함께 내려준다.
     */
    @ExceptionHandler(RejoinRestrictedException.class)
    public ResponseEntity<RejoinRestrictedErrorResponse> handleRejoinRestricted(RejoinRestrictedException e,
            HttpServletRequest request) {
        return respondWithAlert(e, request, RejoinRestrictedErrorResponse.of(e));
    }

    /**
     * 부가 정보가 붙는 4xx 응답을 경고 로그·Discord 알림과 함께 내려준다.
     */
    private <T> ResponseEntity<T> respondWithAlert(BusinessException e, HttpServletRequest request, T body) {
        ErrorCode errorCode = e.getErrorCode();
        log.warn("BusinessException — code: {}, message: {}", errorCode.name(), errorCode.getMessage());
        discordNotifier.notifyFourXx(request, errorCode);
        return ResponseEntity.status(errorCode.getStatus()).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .findFirst()
                .orElse(ErrorCode.INVALID_INPUT.getMessage());
        return ResponseEntity.badRequest().body(new ErrorResponse(ErrorCode.INVALID_INPUT.name(), message));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException e) {
        String message = e.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .findFirst()
                .orElse(ErrorCode.INVALID_INPUT.getMessage());
        return ResponseEntity.badRequest().body(new ErrorResponse(ErrorCode.INVALID_INPUT.name(), message));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleMethodValidation(HandlerMethodValidationException e) {
        return ResponseEntity.badRequest().body(ErrorResponse.of(ErrorCode.INVALID_INPUT));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(MissingServletRequestParameterException e) {
        return ResponseEntity.badRequest().body(new ErrorResponse(ErrorCode.INVALID_INPUT.name(), e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleNotReadable(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(ErrorResponse.of(ErrorCode.INVALID_INPUT));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.badRequest().body(ErrorResponse.of(ErrorCode.INVALID_INPUT));
    }

    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<ErrorResponse> handlePropertyReference(PropertyReferenceException e) {
        return ResponseEntity.badRequest().body(ErrorResponse.of(ErrorCode.INVALID_INPUT));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Void> handleNoResourceFound(NoResourceFoundException e) {
        return ResponseEntity.notFound().build();
    }

    /**
     * 경로는 있지만 지원하지 않는 메서드면 Allow 헤더에 지원 메서드를 담아 405를 내려준다.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(ErrorCode.METHOD_NOT_ALLOWED.getStatus())
                .headers(e.getHeaders())
                .body(ErrorResponse.of(ErrorCode.METHOD_NOT_ALLOWED));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleException(Exception e, HttpServletRequest request) {
        log.error("Unhandled exception", e);
        discordNotifier.notifyFiveXx(request, e);
        return ResponseEntity.internalServerError().body(ErrorResponse.of(ErrorCode.INTERNAL_ERROR));
    }
}
