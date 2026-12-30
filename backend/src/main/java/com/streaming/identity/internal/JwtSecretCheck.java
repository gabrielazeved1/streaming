package com.streaming.identity.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// a validação por bean validation imprimiria o valor da chave no log ao falhar
@Component
class JwtSecretCheck {

    private static final int MIN_LENGTH = 32;

    JwtSecretCheck(@Value("${streaming.security.jwt.secret:}") String secret) {
        if (secret.length() < MIN_LENGTH) {
            throw new IllegalStateException("defina JWT_SECRET com pelo menos " + MIN_LENGTH + " caracteres");
        }
    }
}
