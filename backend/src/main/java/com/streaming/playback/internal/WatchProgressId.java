package com.streaming.playback.internal;

import java.io.Serializable;

record WatchProgressId(Long userId, Long movieId) implements Serializable {
}
