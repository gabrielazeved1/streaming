package com.streaming.media.internal;

import java.util.List;

// escada do adr-0002, sem ampliar o original (rn10)
final class QualityLadder {

    record Quality(int height, int videoKbps, int audioKbps) {
    }

    private static final List<Quality> LADDER = List.of(
            new Quality(360, 800, 96), new Quality(720, 2800, 128), new Quality(1080, 5000, 128));

    private QualityLadder() {
    }

    static List<Quality> forSourceHeight(int height) {
        List<Quality> fitting = LADDER.stream().filter(quality -> quality.height() <= height).toList();
        if (!fitting.isEmpty()) {
            return fitting;
        }
        // abaixo de 360p fica uma qualidade só, na altura do original; o libx264 exige altura par
        Quality lowest = LADDER.getFirst();
        return List.of(new Quality(height - height % 2, lowest.videoKbps(), lowest.audioKbps()));
    }
}
