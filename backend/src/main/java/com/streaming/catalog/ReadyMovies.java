package com.streaming.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

// só filmes READY, a mesma visibilidade dos detalhes (rn04)
public interface ReadyMovies {

    Optional<ReadyMovie> findReady(long id);

    // a ordem da lista não é garantida, e ids fora de READY ou inexistentes ficam de fora
    List<ReadyMovie> findReady(Collection<Long> ids);
}
