package com.streaming.media.internal;

import com.streaming.catalog.MovieProcessing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

// roda depois do flyway e antes de o servidor web aceitar envios: um envio aceito agora não é confundido com um
// interrompido, como aconteceria com o ApplicationReadyEvent (rn07)
@Component
class ConversionRecovery implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(ConversionRecovery.class);

    private final MovieProcessing movieProcessing;
    private final MediaStorage storage;

    ConversionRecovery(MovieProcessing movieProcessing, MediaStorage storage) {
        this.movieProcessing = movieProcessing;
        this.storage = storage;
    }

    @Override
    public void afterSingletonsInstantiated() {
        int interrupted = movieProcessing.failInterruptedConversions(FailureMessage.INTERRUPTED);
        // hls-*, old-* e conversao.lock são do script manual e ficam
        storage.cleanTemp("upload-", "transcode-");
        log.info("{} conversões interrompidas marcadas como falha", interrupted);
    }
}
