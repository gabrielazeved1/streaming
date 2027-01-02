package com.streaming.media.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class FailureMessageTest {

    private static final Path ROOT = Path.of("/data/media");

    @Test
    void shouldJoinTheLastLinesWithoutTheMediaRoot() {
        assertThat(FailureMessage.failed(List.of("linha 1", "/data/media/originals/42.mp4: Invalid data"), ROOT))
                .isEqualTo("A conversão falhou: linha 1 originals/42.mp4: Invalid data");
    }

    @Test
    void shouldDropMemoryAddresses() {
        assertThat(FailureMessage.failed(List.of("[mov,mp4,m4a,3gp,3g2,mj2 @ 0x55d0c2a1b2c0] moov atom not found"), ROOT))
                .isEqualTo("A conversão falhou: [mov,mp4,m4a,3gp,3g2,mj2] moov atom not found");
    }

    @Test
    void shouldKeepTheEndOfLongMessagesWithin500Characters() {
        String longLine = "a".repeat(790) + "fim do erro";

        String message = FailureMessage.failed(List.of(longLine), ROOT);

        assertThat(message).hasSize(500).startsWith("A conversão falhou: …").endsWith("fim do erro");
    }

    @Test
    void shouldExplainWhenThereIsNoOutput() {
        assertThat(FailureMessage.failed(List.of(), ROOT)).isEqualTo("A conversão falhou: o ffmpeg terminou sem mensagem.");
    }

    @Test
    void shouldNameTheTimeoutInMinutes() {
        assertThat(FailureMessage.timedOut(Duration.ofHours(2))).isEqualTo("A conversão passou do tempo limite de 120 min.");
    }

    @Test
    void shouldRoundUpTimeoutsShorterThanAMinute() {
        assertThat(FailureMessage.timedOut(Duration.ofSeconds(1))).isEqualTo("A conversão passou do tempo limite de 1 min.");
    }

    @Test
    void shouldUseTheExactRestartMessageOfRn07() {
        assertThat(FailureMessage.INTERRUPTED).isEqualTo("conversão interrompida por reinício");
    }

    @Test
    void shouldHaveAGenericMessageForUnexpectedErrors() {
        assertThat(FailureMessage.unexpected()).isEqualTo("A conversão falhou por um erro inesperado.");
    }
}
