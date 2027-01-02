package com.streaming.media.internal;

import java.io.InputStream;
import java.nio.file.Path;

// caminhos sempre relativos à raiz de mídia e montados por id; trocar por um armazenamento de objetos é trocar a implementação (adr-0006)
interface MediaStorage {

    // grava em tmp/{tempName} sem carregar o fluxo na memória e devolve os bytes gravados
    long writeTemp(InputStream content, String tempName, long maxBytes);

    void move(String from, String to);

    void delete(String relativePath);

    Path resolve(String relativePath);

    void cleanTemp(String... prefixes);
}
