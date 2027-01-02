package com.streaming.catalog.internal;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// o limite de cima muda a cada ano, então não cabe num @Max fixo (rn05)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ReleaseYearValidator.class)
@interface ReleaseYear {

    String message() default "O ano está fora do intervalo aceito.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
