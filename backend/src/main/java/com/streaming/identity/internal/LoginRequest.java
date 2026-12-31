package com.streaming.identity.internal;

import jakarta.validation.constraints.NotBlank;

record LoginRequest(
        @NotBlank(message = "Informe seu e-mail.")
        String email,

        @NotBlank(message = "Informe sua senha.")
        String password) {

    LoginRequest {
        email = email == null ? null : email.strip();
    }
}
