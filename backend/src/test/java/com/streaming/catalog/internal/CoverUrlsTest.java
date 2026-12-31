package com.streaming.catalog.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CoverUrlsTest {

    @Test
    void shouldReturnNullWithoutCover() {
        assertThat(new CoverUrls("").urlFor(null)).isNull();
    }

    @Test
    void shouldUseTheSameOriginWhenBaseIsEmpty() {
        assertThat(new CoverUrls("").urlFor("covers/42.jpg")).isEqualTo("/covers/42.jpg");
    }

    @Test
    void shouldPrefixTheConfiguredBase() {
        assertThat(new CoverUrls("https://cdn.exemplo.com").urlFor("covers/42.jpg"))
                .isEqualTo("https://cdn.exemplo.com/covers/42.jpg");
    }

    @Test
    void shouldNotDoubleTheSlashWhenBaseEndsWithOne() {
        assertThat(new CoverUrls("https://cdn.exemplo.com/").urlFor("covers/42.jpg"))
                .isEqualTo("https://cdn.exemplo.com/covers/42.jpg");
    }
}
