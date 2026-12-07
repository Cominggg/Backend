package com.Coming.Backend.upload.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;

public class UploadNotFoundException extends BusinessException {

    public UploadNotFoundException() {
        super(ErrorCode.UPLOAD_NOT_FOUND);
    }
}
