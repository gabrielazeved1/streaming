package com.streaming.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class JwtSecretCheckTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner().withUserConfiguration(JwtSecretCheck.class);

    @Test
    void shouldRefuseToStartWhenSecretIsMissing() {
        contextRunner.run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("JWT_SECRET");
        });
    }

    @Test
    void shouldRefuseShortSecretWithoutLeakingItsValue() {
        var shortSecret = "s3gr3d0-curt0-".repeat(2) + "abc";

        contextRunner.withPropertyValues("streaming.security.jwt.secret=" + shortSecret).run(context -> {
            assertThat(shortSecret).hasSize(31);
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .hasMessageContaining("JWT_SECRET")
                    .hasMessageNotContaining(shortSecret);
            assertThat(context.getStartupFailure()).hasMessageNotContaining(shortSecret);
        });
    }

    @Test
    void shouldStartWithSecretOfAtLeast32Characters() {
        contextRunner.withPropertyValues("streaming.security.jwt.secret=" + "a".repeat(32))
                .run(context -> assertThat(context).hasNotFailed());
    }
}
