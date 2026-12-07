package com.Coming.Backend.upload.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;

public class UploadSizeExceededException extends BusinessException {

    public UploadSizeExceededException() {
        super(ErrorCode.UPLOAD_SIZE_EXCEEDED);
    }
}
