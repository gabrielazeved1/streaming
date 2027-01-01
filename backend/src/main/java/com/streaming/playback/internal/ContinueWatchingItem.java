package com.streaming.playback.internal;

record ContinueWatchingItem(long movieId, String title, String coverUrl, int durationSeconds, int positionSeconds) {
}
