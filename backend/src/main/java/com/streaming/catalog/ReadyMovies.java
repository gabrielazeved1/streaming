package com.streaming.catalog;

import java.util.Optional;

// só filmes READY, a mesma visibilidade dos detalhes (rn04)
public interface ReadyMovies {

    Optional<ReadyMovie> findReady(long id);
}
