package com.streaming.catalog.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// o banco guarda só o caminho relativo, então trocar a base pela url de uma cdn é configuração (adr-0006)
@Component
class CoverUrls {

    private final String baseUrl;

    CoverUrls(@Value("${streaming.media.public-base-url:}") String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    String urlFor(String coverPath) {
        return coverPath == null ? null : baseUrl + "/" + coverPath;
    }
}
