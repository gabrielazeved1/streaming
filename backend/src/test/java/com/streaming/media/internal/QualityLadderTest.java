package com.streaming.media.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.streaming.media.internal.QualityLadder.Quality;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class QualityLadderTest {

    @ParameterizedTest
    @CsvSource({"1080, '360,720,1080'", "2160, '360,720,1080'", "720, '360,720'", "1079, '360,720'",
            "480, '360'", "360, '360'", "240, '240'", "181, '180'"})
    void shouldNeverUpscale(int sourceHeight, String expectedHeights) {
        assertThat(QualityLadder.forSourceHeight(sourceHeight)).extracting(Quality::height)
                .map(String::valueOf)
                .containsExactly(expectedHeights.split(","));
    }

    @Test
    void shouldUseTheBitratesOfTheLadder() {
        assertThat(QualityLadder.forSourceHeight(1080)).containsExactly(
                new Quality(360, 800, 96), new Quality(720, 2800, 128), new Quality(1080, 5000, 128));
    }

    @Test
    void shouldUse360pBitratesBelow360() {
        assertThat(QualityLadder.forSourceHeight(240)).containsExactly(new Quality(240, 800, 96));
    }
}
