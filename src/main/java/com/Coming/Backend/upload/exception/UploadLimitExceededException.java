package com.Coming.Backend.upload.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;

public class UploadLimitExceededException extends BusinessException {

    public UploadLimitExceededException() {
        super(ErrorCode.UPLOAD_LIMIT_EXCEEDED);
    }
}
