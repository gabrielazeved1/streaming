package com.streaming.catalog.internal;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorFactory;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReleaseYearValidatorTest {

    private static final Clock JAN_2_2027 = Clock.fixed(Instant.parse("2027-01-02T10:00:00Z"), ZoneOffset.UTC);

    private record Subject(@ReleaseYear Integer year) {
    }

    private ValidatorFactory factory;
    private Validator validator;

    @BeforeEach
    void setUp() {
        factory = Validation.byDefaultProvider().configure()
                .messageInterpolator(new ParameterMessageInterpolator())
                .constraintValidatorFactory(new FixedClockFactory())
                .buildValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterEach
    void tearDown() {
        factory.close();
    }

    @ParameterizedTest
    @ValueSource(ints = {1888, 1927, 2027, 2028})
    void shouldAcceptYearsFrom1888ToNextYear(int year) {
        assertThat(validator.validate(new Subject(year))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {1887, 2029})
    void shouldRejectYearsOutsideTheRangeNamingTheLastYear(int year) {
        Set<ConstraintViolation<Subject>> violations = validator.validate(new Subject(year));

        assertThat(violations).extracting(ConstraintViolation::getMessage)
                .containsExactly("O ano precisa estar entre 1888 e 2028.");
    }

    @Test
    void shouldLeaveNullToNotNull() {
        assertThat(validator.validate(new Subject(null))).isEmpty();
    }

    private static final class FixedClockFactory implements ConstraintValidatorFactory {

        @Override
        @SuppressWarnings("unchecked")
        public <T extends ConstraintValidator<?, ?>> T getInstance(Class<T> key) {
            if (key == ReleaseYearValidator.class) {
                return (T) new ReleaseYearValidator(JAN_2_2027);
            }
            try {
                return key.getDeclaredConstructor().newInstance();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public void releaseInstance(ConstraintValidator<?, ?> instance) {
        }
    }
}
