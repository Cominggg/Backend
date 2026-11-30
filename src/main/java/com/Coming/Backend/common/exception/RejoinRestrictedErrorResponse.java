package com.Coming.Backend.common.exception;

import com.Coming.Backend.auth.exception.RejoinRestrictedException;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;

/**
 * REJOIN_RESTRICTED 전용 에러 응답. 공통 형식(code, message)에 다시 가입할 수 있는 시각(KST)을 더한다.
 */
public record RejoinRestrictedErrorResponse(
        String code,
        String message,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime rejoinAvailableAt
) {

    public static RejoinRestrictedErrorResponse of(RejoinRestrictedException e) {
        ErrorCode errorCode = e.getErrorCode();
        return new RejoinRestrictedErrorResponse(errorCode.name(), errorCode.getMessage(), e.getRejoinAvailableAt());
    }
}
