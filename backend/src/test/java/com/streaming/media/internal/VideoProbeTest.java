package com.streaming.media.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.streaming.media.MediaTestSupport;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class VideoProbeTest {

    private final VideoProbe probe = new VideoProbe(new ProcessRunner(), JsonMapper.shared());

    @TempDir
    private Path dir;

    private Optional<ProbeResult> probe(Path file) {
        return probe.probe(file, dir.resolve("ffprobe.log"));
    }

    @Test
    void shouldRecognizeMp4WithAudio() {
        ProbeResult result = probe(MediaTestSupport.video(dir, "filme.mp4", 1280, 720, true)).orElseThrow();

        assertThat(result.height()).isEqualTo(720);
        assertThat(result.durationSeconds()).isCloseTo(3.0, within(0.2));
        assertThat(result.hasAudio()).isTrue();
        assertThat(result.demuxer()).isEqualTo("mov");
        assertThat(result.extension()).isEqualTo("mp4");
    }

    @Test
    void shouldRecognizeVideoWithoutAudio() {
        ProbeResult result = probe(MediaTestSupport.video(dir, "mudo.mp4", 320, 180, false)).orElseThrow();

        assertThat(result.height()).isEqualTo(180);
        assertThat(result.hasAudio()).isFalse();
    }

    @Test
    void shouldNotRecognizeText() {
        assertThat(probe(MediaTestSupport.text(dir, "nota.mp4", "não sou um vídeo"))).isEmpty();
    }

    @Test
    void shouldNotRecognizeAnImage() {
        assertThat(probe(MediaTestSupport.image(dir, "capa.png"))).isEmpty();
    }

    @Test
    void shouldNotRecognizeAudioWithAttachedCover() {
        assertThat(probe(MediaTestSupport.audioWithCover(dir, "musica.m4a"))).isEmpty();
    }

    @Test
    void shouldNotRecognizeAudioOnly() {
        assertThat(probe(MediaTestSupport.audioOnly(dir, "som.wav"))).isEmpty();
    }

    @Test
    void shouldNotRecognizeAPlaylistPointingToServerFiles() {
        assertThat(probe(MediaTestSupport.playlist(dir, "lista.m3u8"))).isEmpty();
    }

    @Test
    void shouldRecognizeMatroska() {
        ProbeResult result = probe(MediaTestSupport.videoInContainer(dir, "filme.mkv", "matroska")).orElseThrow();

        assertThat(result.demuxer()).isEqualTo("matroska");
        assertThat(result.extension()).isEqualTo("mkv");
    }

    @Test
    void shouldRecognizeMpegTs() {
        ProbeResult result = probe(MediaTestSupport.videoInContainer(dir, "filme.ts", "mpegts")).orElseThrow();

        assertThat(result.demuxer()).isEqualTo("mpegts");
        assertThat(result.extension()).isEqualTo("ts");
    }
}
