package com.streaming.media.internal;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

class VideoNotAcceptedException extends ErrorResponseException {

    VideoNotAcceptedException() {
        super(HttpStatus.CONFLICT);
    }
}
