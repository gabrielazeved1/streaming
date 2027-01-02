package com.streaming.playback.internal;

record PlaybackResponse(String title, String hlsUrl, Integer durationSeconds, int resumePositionSeconds) {
}
