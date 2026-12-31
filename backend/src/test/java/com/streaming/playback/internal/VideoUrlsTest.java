package com.streaming.playback.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VideoUrlsTest {

    @Test
    void shouldUseTheSameOriginWhenBaseIsEmpty() {
        assertThat(new VideoUrls("").urlFor("movies/1/master.m3u8")).isEqualTo("/videos/movies/1/master.m3u8");
    }

    @Test
    void shouldPrefixTheConfiguredBase() {
        assertThat(new VideoUrls("https://cdn.exemplo").urlFor("movies/1/master.m3u8"))
                .isEqualTo("https://cdn.exemplo/videos/movies/1/master.m3u8");
    }

    @Test
    void shouldNotDoubleTheSlashWhenBaseEndsWithOne() {
        assertThat(new VideoUrls("https://cdn.exemplo/").urlFor("movies/1/master.m3u8"))
                .isEqualTo("https://cdn.exemplo/videos/movies/1/master.m3u8");
    }
}
