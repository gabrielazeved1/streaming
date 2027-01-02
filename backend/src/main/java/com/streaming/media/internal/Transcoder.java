package com.streaming.media.internal;

import java.nio.file.Path;

// grava o hls em outputDir; quem move para movies/{id} é o job, só no sucesso (adr-0005)
interface Transcoder {

    TranscodeResult transcode(long movieId, Path source, ProbeResult probe, Path outputDir);
}
