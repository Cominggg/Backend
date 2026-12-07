package com.Coming.Backend.upload.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;

public class UploadContentTypeNotAllowedException extends BusinessException {

    public UploadContentTypeNotAllowedException() {
        super(ErrorCode.UPLOAD_CONTENT_TYPE_NOT_ALLOWED);
    }
}
