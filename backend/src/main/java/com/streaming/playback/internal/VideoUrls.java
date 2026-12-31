package com.streaming.playback.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// mesma base das capas: vídeo e capa saem da mesma borda, e trocar por uma cdn é configuração (adr-0006)
@Component
class VideoUrls {

    private final String baseUrl;

    VideoUrls(@Value("${streaming.media.public-base-url:}") String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    String urlFor(String hlsPath) {
        return baseUrl + "/videos/" + hlsPath;
    }
}
