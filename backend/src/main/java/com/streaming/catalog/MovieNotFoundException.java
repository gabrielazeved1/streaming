package com.streaming.catalog;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

// título e detalhe vêm do messages.properties; serve também ao filme que existe mas não está disponível (rn04)
public class MovieNotFoundException extends ErrorResponseException {

    public MovieNotFoundException() {
        super(HttpStatus.NOT_FOUND);
    }
}
