package com.streaming.media.internal;

import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties("streaming.media")
record MediaProperties(Path root, DataSize maxVideoSize, int transcodeQueueCapacity, Duration transcodeTimeout) {
}
