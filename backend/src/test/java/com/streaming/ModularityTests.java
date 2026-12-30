package com.streaming;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTests {

    private final ApplicationModules modules = ApplicationModules.of(StreamingApplication.class);

    @Test
    void shouldRespectModuleBoundaries() {
        modules.verify();
    }
}
