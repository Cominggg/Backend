package com.Coming.Backend.auth.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;
import java.time.LocalDateTime;
import lombok.Getter;

@Getter
public class RejoinRestrictedException extends BusinessException {

    /** 다시 가입할 수 있는 시각(보관 만료 시각, KST) */
    private final LocalDateTime rejoinAvailableAt;

    public RejoinRestrictedException(LocalDateTime rejoinAvailableAt) {
        super(ErrorCode.REJOIN_RESTRICTED);
        this.rejoinAvailableAt = rejoinAvailableAt;
    }
}
