package com.streaming.identity.internal;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

record RegisterRequest(
        @NotBlank(message = "Informe seu nome.")
        @Size(max = 100, message = "O nome pode ter no máximo 100 caracteres.")
        String name,

        @NotBlank(message = "Informe seu e-mail.")
        @Email(message = "Informe um e-mail válido.")
        @Size(max = 254, message = "Informe um e-mail válido.")
        String email,

        @NotNull(message = "A senha precisa ter pelo menos 8 caracteres.")
        @Size(min = 8, message = "A senha precisa ter pelo menos 8 caracteres.")
        @MaxUtf8Bytes(value = 72, message = "A senha pode ter no máximo 72 bytes (letras acentuadas contam como 2).")
        String password) {

    // espaços nas pontas não tornam o e-mail inválido: saem antes da validação
    RegisterRequest {
        name = name == null ? null : name.strip();
        email = email == null ? null : email.strip();
    }
}
