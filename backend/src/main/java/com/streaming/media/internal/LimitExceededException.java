package com.streaming.media.internal;

// o armazenamento não sabe se o arquivo é vídeo ou capa; cada envio traduz para o 413 com a mensagem certa
class LimitExceededException extends RuntimeException {

    LimitExceededException(long maxBytes) {
        super("o arquivo passou de " + maxBytes + " bytes");
    }
}
