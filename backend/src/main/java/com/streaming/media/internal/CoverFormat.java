package com.streaming.media.internal;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

// o formato vem dos primeiros bytes, não do nome nem do tipo que o navegador informou (rn09)
final class CoverFormat {

    private static final int MIN_BYTES = 12;
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] RIFF = "RIFF".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] WEBP = "WEBP".getBytes(StandardCharsets.US_ASCII);

    private CoverFormat() {
    }

    static Optional<String> extensionOf(byte[] head) {
        if (head.length < MIN_BYTES) {
            return Optional.empty();
        }
        if (startsWith(head, 0, JPEG)) {
            return Optional.of("jpg");
        }
        if (startsWith(head, 0, PNG)) {
            return Optional.of("png");
        }
        // riff guarda o tamanho nos bytes 4 a 7 e o tipo nos bytes 8 a 11
        if (startsWith(head, 0, RIFF) && startsWith(head, 8, WEBP)) {
            return Optional.of("webp");
        }
        return Optional.empty();
    }

    private static boolean startsWith(byte[] content, int offset, byte[] signature) {
        return Arrays.equals(content, offset, offset + signature.length, signature, 0, signature.length);
    }
}
