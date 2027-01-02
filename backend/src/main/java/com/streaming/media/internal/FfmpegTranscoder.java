package com.streaming.media.internal;

import com.streaming.media.internal.QualityLadder.Quality;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

// mesmos parâmetros do scripts/converter-video.sh, conferidos na fase 4
@Component
class FfmpegTranscoder implements Transcoder {

    private final ProcessRunner processes;
    private final MediaProperties properties;

    FfmpegTranscoder(ProcessRunner processes, MediaProperties properties) {
        this.processes = processes;
        this.properties = properties;
    }

    @Override
    public TranscodeResult transcode(long movieId, Path source, ProbeResult probe, Path outputDir) {
        createDirectory(outputDir);
        Path log = outputDir.resolveSibling("ffmpeg.log");
        ProcessRunner.Result result = processes.run(command(source, probe, outputDir), properties.transcodeTimeout(), log);
        if (result.timedOut()) {
            return TranscodeResult.failure(FailureMessage.timedOut(properties.transcodeTimeout()));
        }
        if (result.exitCode() != 0 || !Files.exists(outputDir.resolve("master.m3u8"))) {
            return TranscodeResult.failure(FailureMessage.failed(result.lastLines(), properties.root()));
        }
        return TranscodeResult.success();
    }

    private static List<String> command(Path source, ProbeResult probe, Path outputDir) {
        List<Quality> qualities = QualityLadder.forSourceHeight(probe.height());
        // o demuxer forçado impede que uma playlist disfarçada faça o ffmpeg abrir outros arquivos
        List<String> command = new ArrayList<>(List.of("ffmpeg", "-nostdin", "-hide_banner", "-loglevel", "error",
                "-protocol_whitelist", "file", "-f", probe.demuxer(), "-i", source.toString(),
                "-filter_complex", filter(qualities)));
        List<String> streams = new ArrayList<>();
        for (int i = 0; i < qualities.size(); i++) {
            Quality quality = qualities.get(i);
            int kbps = quality.videoKbps();
            command.addAll(List.of("-map", "[s" + i + "]", "-c:v:" + i, "libx264", "-b:v:" + i, kbps + "k",
                    "-maxrate:v:" + i, (kbps * 107 / 100) + "k", "-bufsize:v:" + i, (kbps * 3 / 2) + "k"));
            String name = "name:" + quality.height() + "p";
            if (probe.hasAudio()) {
                command.addAll(List.of("-map", "0:a:0", "-c:a:" + i, "aac", "-b:a:" + i, quality.audioKbps() + "k",
                        "-ac:a:" + i, "2"));
                streams.add("v:" + i + ",a:" + i + "," + name);
            } else {
                streams.add("v:" + i + "," + name);
            }
        }
        command.addAll(List.of("-preset", "veryfast", "-profile:v", "main", "-force_key_frames", "expr:gte(t,n_forced*2)",
                "-f", "hls", "-hls_time", "6", "-hls_playlist_type", "vod", "-hls_flags", "independent_segments",
                "-hls_segment_filename", outputDir.resolve("%v/seg_%05d.ts").toString(),
                "-master_pl_name", "master.m3u8", "-var_stream_map", String.join(" ", streams),
                outputDir.resolve("%v/index.m3u8").toString()));
        return command;
    }

    // o -2 mantém a proporção com largura par
    private static String filter(List<Quality> qualities) {
        StringBuilder filter = new StringBuilder("[0:v]split=" + qualities.size());
        for (int i = 0; i < qualities.size(); i++) {
            filter.append("[v").append(i).append(']');
        }
        for (int i = 0; i < qualities.size(); i++) {
            filter.append(";[v").append(i).append("]scale=-2:").append(qualities.get(i).height())
                    .append("[s").append(i).append(']');
        }
        return filter.toString();
    }

    private static void createDirectory(Path dir) {
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível criar " + dir, e);
        }
    }
}
