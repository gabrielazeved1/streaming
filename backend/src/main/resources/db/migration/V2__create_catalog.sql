-- busca por título sem diferenciar acentos
CREATE EXTENSION IF NOT EXISTS unaccent;

CREATE TABLE movies (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title            VARCHAR(200)  NOT NULL CHECK (length(trim(title)) > 0),
    synopsis         VARCHAR(2000) NOT NULL DEFAULT '',
    -- o teto (ano atual + 1) muda com o tempo e é validado no cadastro
    release_year     INTEGER       NOT NULL CHECK (release_year >= 1888),
    duration_seconds INTEGER       NULL CHECK (duration_seconds > 0),
    age_rating       VARCHAR(2)    NOT NULL CHECK (age_rating IN ('L', '10', '12', '14', '16', '18')),
    cover_path       VARCHAR(255)  NULL,
    original_path    VARCHAR(255)  NULL,
    hls_path         VARCHAR(255)  NULL,
    status           VARCHAR(10)   NOT NULL DEFAULT 'DRAFT'
                     CHECK (status IN ('DRAFT', 'PROCESSING', 'READY', 'FAILED')),
    failure_message  VARCHAR(500)  NULL,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX movies_status_created_idx ON movies (status, created_at DESC, id DESC);

-- na imagem alpine (musl) a ordenação padrão compara bytes e poria "Ação" depois de "Aventura"
CREATE TABLE genres (
    id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(50) COLLATE "pt-BR-x-icu" NOT NULL UNIQUE CHECK (length(trim(name)) > 0)
);

INSERT INTO genres (name) VALUES
    ('Ação'), ('Animação'), ('Aventura'), ('Comédia'), ('Documentário'),
    ('Drama'), ('Fantasia'), ('Ficção científica'), ('Suspense'), ('Terror');

CREATE TABLE movie_genres (
    movie_id BIGINT NOT NULL REFERENCES movies (id) ON DELETE CASCADE,
    genre_id BIGINT NOT NULL REFERENCES genres (id),
    PRIMARY KEY (movie_id, genre_id)
);

CREATE INDEX movie_genres_genre_idx ON movie_genres (genre_id);
