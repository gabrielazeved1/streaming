package com.streaming.media.internal;

record ProbeResult(int height, double durationSeconds, boolean hasAudio, String demuxer, String extension) {
}
