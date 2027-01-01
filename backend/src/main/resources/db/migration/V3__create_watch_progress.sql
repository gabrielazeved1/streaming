-- o teto da posição é a duração do filme, que mora em movies, e é conferido no serviço
CREATE TABLE watch_progress (
    user_id          BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    movie_id         BIGINT      NOT NULL REFERENCES movies (id) ON DELETE CASCADE,
    position_seconds INTEGER     NOT NULL CHECK (position_seconds >= 0),
    completed        BOOLEAN     NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, movie_id)
);

CREATE INDEX watch_progress_user_recent_idx ON watch_progress (user_id, updated_at DESC);

-- a cascata apaga por movie_id, que não é o começo da chave primária
CREATE INDEX watch_progress_movie_idx ON watch_progress (movie_id);
