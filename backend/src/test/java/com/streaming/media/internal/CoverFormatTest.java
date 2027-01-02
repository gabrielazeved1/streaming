package com.streaming.media.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class CoverFormatTest {

    private static byte[] bytes(int... values) {
        byte[] result = new byte[Math.max(values.length, 16)];
        for (int i = 0; i < values.length; i++) {
            result[i] = (byte) values[i];
        }
        return result;
    }

    private static byte[] ascii(String text) {
        byte[] content = text.getBytes(StandardCharsets.US_ASCII);
        byte[] result = new byte[Math.max(content.length, 16)];
        System.arraycopy(content, 0, result, 0, content.length);
        return result;
    }

    @Test
    void shouldRecognizeJpeg() {
        assertThat(CoverFormat.extensionOf(bytes(0xFF, 0xD8, 0xFF, 0xE0))).contains("jpg");
    }

    @Test
    void shouldRecognizePng() {
        assertThat(CoverFormat.extensionOf(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))).contains("png");
    }

    @Test
    void shouldRecognizeWebp() {
        assertThat(CoverFormat.extensionOf(ascii("RIFF\u0000\u0000\u0000\u0000WEBPVP8 "))).contains("webp");
    }

    @Test
    void shouldRefusePdf() {
        assertThat(CoverFormat.extensionOf(ascii("%PDF-1.7 qualquer coisa"))).isEmpty();
    }

    @Test
    void shouldRefuseText() {
        assertThat(CoverFormat.extensionOf(ascii("não sou uma imagem, juro"))).isEmpty();
    }

    @Test
    void shouldRefuseOtherRiffFiles() {
        assertThat(CoverFormat.extensionOf(ascii("RIFF\u0000\u0000\u0000\u0000WAVEfmt "))).isEmpty();
    }

    @Test
    void shouldRefuseFewerThan12Bytes() {
        assertThat(CoverFormat.extensionOf(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})).isEmpty();
    }
}
