package com.streaming.catalog.internal;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Clock;
import java.time.Year;

// o spring cria o validador pelo construtor, com o mesmo clock do resto da aplicação
class ReleaseYearValidator implements ConstraintValidator<ReleaseYear, Integer> {

    private static final int FIRST_FILM_YEAR = 1888;

    private final Clock clock;

    ReleaseYearValidator(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean isValid(Integer year, ConstraintValidatorContext context) {
        if (year == null) {
            return true;
        }
        int lastYear = Year.now(clock).getValue() + 1;
        if (year >= FIRST_FILM_YEAR && year <= lastYear) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(
                        "O ano precisa estar entre " + FIRST_FILM_YEAR + " e " + lastYear + ".")
                .addConstraintViolation();
        return false;
    }
}
