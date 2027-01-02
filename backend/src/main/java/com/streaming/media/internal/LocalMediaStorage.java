package com.streaming.media.internal;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

@Component
class LocalMediaStorage implements MediaStorage {

    private static final Pattern ALLOWED = Pattern.compile("^(originals|movies|covers|tmp)/[A-Za-z0-9._/-]+$");
    private static final List<String> FOLDERS = List.of("originals", "movies", "covers", "tmp");
    private static final int BUFFER_SIZE = 64 * 1024;

    private final Path root;

    LocalMediaStorage(MediaProperties properties) {
        this.root = properties.root().toAbsolutePath().normalize();
        try {
            for (String folder : FOLDERS) {
                Files.createDirectories(root.resolve(folder));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("não foi possível preparar a pasta de mídia " + root, e);
        }
    }

    @Override
    public long writeTemp(InputStream content, String tempName, long maxBytes) {
        Path target = resolve("tmp/" + tempName);
        long total = 0;
        try (OutputStream out = Files.newOutputStream(target)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = content.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new LimitExceededException(maxBytes);
                }
                out.write(buffer, 0, read);
            }
        } catch (IOException | RuntimeException e) {
            deleteQuietly(target, e);
            if (e instanceof IOException io) {
                throw new UncheckedIOException("falha ao gravar " + target, io);
            }
            throw (RuntimeException) e;
        }
        return total;
    }

    @Override
    public void move(String from, String to) {
        Path source = resolve(from);
        Path target = resolve(to);
        try {
            // o atomic move não substitui pasta com conteúdo
            if (Files.isDirectory(target)) {
                deleteTree(target);
            }
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao mover " + from + " para " + to, e);
        }
    }

    @Override
    public void delete(String relativePath) {
        try {
            deleteTree(resolve(relativePath));
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao apagar " + relativePath, e);
        }
    }

    @Override
    public Path resolve(String relativePath) {
        if (relativePath == null || !ALLOWED.matcher(relativePath).matches()
                || Stream.of(relativePath.split("/")).anyMatch(".."::equals)) {
            throw new IllegalArgumentException("caminho de mídia fora do layout: " + relativePath);
        }
        Path resolved = root.resolve(relativePath).normalize();
        if (!resolved.startsWith(root)) {
            throw new IllegalArgumentException("caminho de mídia fora da raiz: " + relativePath);
        }
        return resolved;
    }

    @Override
    public void cleanTemp(String... prefixes) {
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(root.resolve("tmp"))) {
            for (Path entry : entries) {
                String name = entry.getFileName().toString();
                if (Stream.of(prefixes).anyMatch(name::startsWith)) {
                    deleteTree(entry);
                }
            }
        } catch (NoSuchFileException e) {
            // sem tmp não há sobra a limpar
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao limpar os temporários", e);
        }
    }

    private static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(path)) {
            for (Path each : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(each);
            }
        }
    }

    private static void deleteQuietly(Path path, Exception original) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            original.addSuppressed(e);
        }
    }
}
