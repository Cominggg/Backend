package com.Coming.Backend.upload.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;

public class UploadObjectMissingException extends BusinessException {

    public UploadObjectMissingException() {
        super(ErrorCode.UPLOAD_OBJECT_MISSING);
    }
}
