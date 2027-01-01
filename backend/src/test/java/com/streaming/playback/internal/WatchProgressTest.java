package com.streaming.playback.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WatchProgressTest {

    @ParameterizedTest
    @CsvSource({ "0, 100, true", "100, 100, true", "50, 100, true", "-1, 100, false", "101, 100, false" })
    void shouldAcceptOnlyPositionsBetweenZeroAndTheDuration(int position, int duration, boolean valid) {
        assertThat(WatchProgress.isValidPosition(position, duration)).isEqualTo(valid);
    }

    @ParameterizedTest
    @CsvSource({ "94, 100, false", "95, 100, true", "100, 100, true", "603, 635, false", "604, 635, true",
            "635, 635, true", "0, 635, false" })
    void shouldBeCompletedFromNinetyFivePercentOfTheDuration(int position, int duration, boolean completed) {
        assertThat(WatchProgress.isCompleted(position, duration)).isEqualTo(completed);
    }

    @ParameterizedTest
    @CsvSource({ "212, false, 212", "1, false, 1", "635, false, 635", "0, false, 0", "212, true, 0",
            "636, false, 0" })
    void shouldResumeOnlyFromAnUnfinishedPositionInsideTheMovie(int position, boolean completed, int expected) {
        var progress = new WatchProgress(1L, 10L, position, completed, Instant.parse("2026-01-01T00:00:00Z"));

        assertThat(progress.resumePosition(635)).isEqualTo(expected);
    }
}
