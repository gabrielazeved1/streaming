package com.streaming.media;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

// nenhum vídeo fica no repositório: cada teste gera o seu com o ffmpeg real (constituição, princípio iii)
public final class MediaTestSupport {

    private static final List<String> FOLDERS = List.of("originals", "movies", "covers", "tmp");

    private MediaTestSupport() {
    }

    public static Path newMediaRoot() {
        try {
            Path root = Files.createTempDirectory("streaming-media-");
            for (String folder : FOLDERS) {
                Files.createDirectories(root.resolve(folder));
            }
            return root;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static void clearMediaRoot(Path root) {
        for (String folder : FOLDERS) {
            try (Stream<Path> entries = Files.list(root.resolve(folder))) {
                for (Path entry : entries.toList()) {
                    deleteTree(entry);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    public static List<String> tempEntries(Path root) {
        try (Stream<Path> entries = Files.list(root.resolve("tmp"))) {
            return entries.map(entry -> entry.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Path video(Path dir, String name, int width, int height, boolean withAudio) {
        Path target = dir.resolve(name);
        List<String> command = new ArrayList<>(List.of("ffmpeg", "-y", "-nostdin", "-v", "error",
                "-f", "lavfi", "-i", "testsrc=duration=3:size=" + width + "x" + height + ":rate=30"));
        if (withAudio) {
            command.addAll(List.of("-f", "lavfi", "-i", "sine=duration=3"));
        }
        command.addAll(List.of("-c:v", "libx264", "-pix_fmt", "yuv420p"));
        if (withAudio) {
            command.addAll(List.of("-c:a", "aac", "-shortest"));
        }
        command.add(target.toString());
        ffmpeg(command);
        return target;
    }

    public static Path videoInContainer(Path dir, String name, String format) {
        Path target = dir.resolve(name);
        ffmpeg(List.of("ffmpeg", "-y", "-nostdin", "-v", "error", "-f", "lavfi",
                "-i", "testsrc=duration=3:size=320x180:rate=30", "-c:v", "libx264", "-pix_fmt", "yuv420p",
                "-f", format, target.toString()));
        return target;
    }

    public static Path image(Path dir, String name) {
        Path target = dir.resolve(name);
        ffmpeg(List.of("ffmpeg", "-y", "-nostdin", "-v", "error", "-f", "lavfi", "-i", "testsrc=size=200x300",
                "-frames:v", "1", target.toString()));
        return target;
    }

    // webp 1x1 sem perda, escrito à mão: nem todo ffmpeg vem com o codificador de webp (o do homebrew não vem)
    public static Path webp(Path dir, String name) {
        int[] content = {0x52, 0x49, 0x46, 0x46, 0x1a, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50, 0x56, 0x50, 0x38,
                0x4c, 0x0d, 0x00, 0x00, 0x00, 0x2f, 0x00, 0x00, 0x00, 0x10, 0x07, 0x10, 0x11, 0x11, 0x88, 0x88, 0xfe,
                0x07, 0x00};
        byte[] bytes = new byte[content.length];
        for (int i = 0; i < content.length; i++) {
            bytes[i] = (byte) content[i];
        }
        try {
            return Files.write(dir.resolve(name), bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Path audioOnly(Path dir, String name) {
        Path target = dir.resolve(name);
        ffmpeg(List.of("ffmpeg", "-y", "-nostdin", "-v", "error", "-f", "lavfi", "-i", "sine=duration=3",
                target.toString()));
        return target;
    }

    // um áudio com capa: a faixa de vídeo é uma imagem anexa, e não um vídeo
    public static Path audioWithCover(Path dir, String name) {
        Path cover = image(dir, "capa-anexa.png");
        Path target = dir.resolve(name);
        ffmpeg(List.of("ffmpeg", "-y", "-nostdin", "-v", "error", "-f", "lavfi", "-i", "sine=duration=3",
                "-i", cover.toString(), "-map", "0:a", "-map", "1:v", "-c:a", "aac", "-c:v", "png",
                "-disposition:v", "attached_pic", target.toString()));
        return target;
    }

    public static Path text(Path dir, String name, String content) {
        return write(dir.resolve(name), content);
    }

    // uma playlist enviada como vídeo faria o ffmpeg ler outro arquivo do servidor
    public static Path playlist(Path dir, String name) {
        return write(dir.resolve(name), "#EXTM3U\n#EXTINF:1,\nfile:///etc/passwd\n");
    }

    public static Path firstBytes(Path source, Path target, int bytes) {
        try {
            byte[] content = Files.readAllBytes(source);
            Files.write(target, Arrays.copyOf(content, Math.min(bytes, content.length)));
            return target;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // o moov fica no começo (faststart) e os quadros são cortados: o ffprobe reconhece e o ffmpeg não converte
    public static Path undecodableVideo(Path dir, String name) {
        Path complete = dir.resolve("completo-" + name);
        ffmpeg(List.of("ffmpeg", "-y", "-nostdin", "-v", "error", "-f", "lavfi",
                "-i", "testsrc=duration=3:size=320x180:rate=30", "-c:v", "libx264", "-pix_fmt", "yuv420p",
                "-movflags", "+faststart", complete.toString()));
        try {
            byte[] content = Files.readAllBytes(complete);
            Path target = dir.resolve(name);
            Files.write(target, Arrays.copyOf(content, mdatOffset(content) + 200));
            return target;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int mdatOffset(byte[] mp4) {
        ByteBuffer boxes = ByteBuffer.wrap(mp4);
        int offset = 0;
        while (offset + 8 <= mp4.length) {
            int size = boxes.getInt(offset);
            String type = new String(mp4, offset + 4, 4, StandardCharsets.US_ASCII);
            if (type.equals("mdat")) {
                return offset;
            }
            offset += size;
        }
        throw new IllegalStateException("mp4 sem caixa mdat");
    }

    private static Path write(Path target, String content) {
        try {
            return Files.writeString(target, content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void ffmpeg(List<String> command) {
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes());
            if (!process.waitFor(60, TimeUnit.SECONDS) || process.exitValue() != 0) {
                process.destroyForcibly();
                throw new IllegalStateException("o ffmpeg não gerou o arquivo de teste: " + output);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("o ffmpeg precisa estar no PATH para os testes de mídia", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static void deleteTree(Path path) throws IOException {
        try (Stream<Path> walk = Files.walk(path)) {
            for (Path each : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(each);
            }
        }
    }
}
