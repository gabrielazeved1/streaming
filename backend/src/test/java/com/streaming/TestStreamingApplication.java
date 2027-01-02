package com.streaming;

import java.util.Arrays;
import java.util.stream.Stream;
import org.springframework.boot.SpringApplication;

public class TestStreamingApplication {

    public static void main(String[] args) {
        // os envios do ng serve ficam em target, fora do volume do compose
        String[] withMediaRoot = Stream.concat(Stream.of("--streaming.media.root=target/media"), Arrays.stream(args))
                .toArray(String[]::new);
        SpringApplication.from(StreamingApplication::main).with(TestcontainersConfiguration.class)
                .withAdditionalProfiles("dev")
                .run(withMediaRoot);
    }
}
