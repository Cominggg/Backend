package com.Coming.Backend.concert.exception;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;

public class ConcertPosterInvalidException extends BusinessException {

    public ConcertPosterInvalidException() {
        super(ErrorCode.CONCERT_POSTER_INVALID);
    }
}
