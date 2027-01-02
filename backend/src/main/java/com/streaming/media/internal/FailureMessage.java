package com.streaming.media.internal;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

// a mensagem vai para a tela do admin e para uma coluna de 500 caracteres
final class FailureMessage {

    static final String INTERRUPTED = "conversão interrompida por reinício";

    private static final int MAX_LENGTH = 500;
    private static final String FAILED_PREFIX = "A conversão falhou: ";
    private static final String CUT_MARK = "…";
    private static final Pattern MEMORY_ADDRESS = Pattern.compile(" @ 0x[0-9a-fA-F]+");

    private FailureMessage() {
    }

    static String failed(List<String> lastLines, Path mediaRoot) {
        String details = String.join(" ", lastLines).strip();
        if (details.isEmpty()) {
            return FAILED_PREFIX + "o ffmpeg terminou sem mensagem.";
        }
        details = details.replace(mediaRoot.toAbsolutePath().normalize() + "/", "");
        details = MEMORY_ADDRESS.matcher(details).replaceAll("");
        if (FAILED_PREFIX.length() + details.length() <= MAX_LENGTH) {
            return FAILED_PREFIX + details;
        }
        // o ffmpeg explica o erro no fim da saída
        int room = MAX_LENGTH - FAILED_PREFIX.length() - CUT_MARK.length();
        return FAILED_PREFIX + CUT_MARK + details.substring(details.length() - room);
    }

    static String timedOut(Duration timeout) {
        long minutes = Math.max(1, (timeout.toSeconds() + 59) / 60);
        return "A conversão passou do tempo limite de " + minutes + " min.";
    }

    static String unexpected() {
        return "A conversão falhou por um erro inesperado.";
    }
}
