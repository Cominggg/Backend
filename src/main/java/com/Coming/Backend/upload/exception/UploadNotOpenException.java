package com.Coming.Backend.upload.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;

public class UploadNotOpenException extends BusinessException {

    public UploadNotOpenException() {
        super(ErrorCode.UPLOAD_NOT_OPEN);
    }
}
