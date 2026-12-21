package com.Coming.Backend.upload.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;

public class UploadStorageUnavailableException extends BusinessException {

    public UploadStorageUnavailableException() {
        super(ErrorCode.UPLOAD_STORAGE_UNAVAILABLE);
    }
}
