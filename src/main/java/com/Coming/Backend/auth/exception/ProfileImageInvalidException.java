package com.Coming.Backend.auth.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;

public class ProfileImageInvalidException extends BusinessException {

    public ProfileImageInvalidException() {
        super(ErrorCode.PROFILE_IMAGE_INVALID);
    }
}
