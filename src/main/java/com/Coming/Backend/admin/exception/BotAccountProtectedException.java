package com.Coming.Backend.admin.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;

public class BotAccountProtectedException extends BusinessException {

    public BotAccountProtectedException() {
        super(ErrorCode.FORBIDDEN);
    }
}
