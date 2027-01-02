package com.streaming.media.internal;

record TranscodeResult(boolean succeeded, String failureMessage) {

    static TranscodeResult success() {
        return new TranscodeResult(true, null);
    }

    static TranscodeResult failure(String message) {
        return new TranscodeResult(false, message);
    }
}
