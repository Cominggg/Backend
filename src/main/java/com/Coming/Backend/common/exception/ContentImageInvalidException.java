package com.Coming.Backend.common.exception;

public class ContentImageInvalidException extends BusinessException {

    public ContentImageInvalidException() {
        super(ErrorCode.CONTENT_IMAGE_INVALID);
    }
}
