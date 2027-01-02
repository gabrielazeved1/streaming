package com.streaming.media.internal;

import java.util.concurrent.Semaphore;
import org.springframework.stereotype.Component;

// reserva o lugar antes de mudar o filme, para a fila cheia ser recusada sem desfazer o PROCESSING (research r8)
@Component
class ConversionSlots {

    private final Semaphore slots;

    ConversionSlots(MediaProperties properties) {
        // a conversão em andamento também ocupa um lugar
        this.slots = new Semaphore(properties.transcodeQueueCapacity() + 1);
    }

    boolean tryReserve() {
        return slots.tryAcquire();
    }

    void release() {
        slots.release();
    }
}
