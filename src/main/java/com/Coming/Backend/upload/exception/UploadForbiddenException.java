package com.Coming.Backend.upload.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;

public class UploadForbiddenException extends BusinessException {

    public UploadForbiddenException() {
        super(ErrorCode.FORBIDDEN);
    }
}
