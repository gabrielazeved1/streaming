package com.streaming.media.internal;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// reconhece pelo conteúdo, nunca pelo nome ou pelo tipo que o navegador informou (rn09)
@Component
class VideoProbe {

    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    // só contêineres de arquivo: playlists e listas de concatenação fariam o ffmpeg abrir outros arquivos
    private static final Map<String, String> EXTENSION_BY_DEMUXER = Map.of(
            "mov", "mp4", "matroska", "mkv", "avi", "avi", "mpegts", "ts");

    private final ProcessRunner processes;
    private final JsonMapper json;

    VideoProbe(ProcessRunner processes, JsonMapper json) {
        this.processes = processes;
        this.json = json;
    }

    Optional<ProbeResult> probe(Path file, Path logFile) {
        ProcessRunner.Result result = processes.run(List.of("ffprobe", "-v", "error", "-protocol_whitelist", "file",
                "-show_entries", "stream=codec_type,width,height:stream_disposition=attached_pic",
                "-show_entries", "format=format_name,duration", "-of", "json", file.toString()), TIMEOUT, logFile);
        if (!result.succeeded()) {
            return Optional.empty();
        }
        return parse(read(logFile));
    }

    private Optional<ProbeResult> parse(String output) {
        JsonNode root;
        try {
            // com -v error a saída de erro vem antes do json, no mesmo arquivo
            int start = output.indexOf('{');
            if (start < 0) {
                return Optional.empty();
            }
            root = json.readTree(output.substring(start));
        } catch (JacksonException e) {
            return Optional.empty();
        }
        Optional<JsonNode> video = root.path("streams").values().stream()
                .filter(stream -> "video".equals(stream.path("codec_type").asString("")))
                .filter(stream -> stream.path("disposition").path("attached_pic").asInt(0) == 0)
                .filter(stream -> stream.path("height").asInt(0) > 0)
                .findFirst();
        boolean hasAudio = root.path("streams").values().stream()
                .anyMatch(stream -> "audio".equals(stream.path("codec_type").asString("")));
        double duration = root.path("format").path("duration").asDouble(0);
        String demuxer = root.path("format").path("format_name").asString("").split(",")[0];
        String extension = EXTENSION_BY_DEMUXER.get(demuxer);
        if (video.isEmpty() || duration <= 0 || extension == null) {
            return Optional.empty();
        }
        return Optional.of(new ProbeResult(video.get().path("height").asInt(), duration, hasAudio, demuxer, extension));
    }

    private static String read(Path logFile) {
        try {
            return Files.readString(logFile);
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível ler a saída do ffprobe em " + logFile, e);
        }
    }
}
