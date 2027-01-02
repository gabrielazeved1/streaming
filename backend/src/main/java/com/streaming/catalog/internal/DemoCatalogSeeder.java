package com.streaming.catalog.internal;

import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// conteúdo livre (prd §1.1): clássicos em domínio público e curtas da blender sob cc by, com créditos no readme
@Component
@Profile("dev")
class DemoCatalogSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoCatalogSeeder.class);

    private record DemoMovie(String title, int year, String ageRating, MovieStatus status, String synopsis,
            List<String> genres) {
    }

    // em ordem de lançamento: todos nascem no mesmo instante, e o id maior (o mais recente) aparece primeiro
    private static final List<DemoMovie> DEMO_MOVIES = List.of(
            new DemoMovie("Viagem à Lua", 1902, "L", MovieStatus.READY,
                    "Um grupo de astrônomos é disparado por um canhão gigante até a Lua, onde encontra paisagens "
                            + "fantásticas e um povo nada hospitaleiro.",
                    List.of("Aventura", "Fantasia", "Ficção científica")),
            new DemoMovie("O Gabinete do Dr. Caligari", 1920, "14", MovieStatus.READY,
                    "Numa cidade de ruas tortas, um hipnotizador exibe um sonâmbulo numa feira, e uma série de crimes "
                            + "começa na mesma noite.",
                    List.of("Suspense", "Terror")),
            new DemoMovie("Nosferatu", 1922, "14", MovieStatus.READY,
                    "Um corretor de imóveis viaja até a Transilvânia para vender uma casa ao misterioso conde Orlok e, "
                            + "sem saber, leva a sombra dele de volta para casa.",
                    List.of("Fantasia", "Terror")),
            new DemoMovie("Sherlock Jr.", 1924, "L", MovieStatus.READY,
                    "Um projecionista que sonha ser detetive adormece durante a sessão e entra, literalmente, no filme "
                            + "que está passando na tela.",
                    List.of("Comédia")),
            new DemoMovie("Em Busca do Ouro", 1925, "L", MovieStatus.READY,
                    "Na corrida do ouro do Alasca, um vagabundo enfrenta a fome, a neve e um urso, e se apaixona numa "
                            + "cidade de garimpeiros.",
                    List.of("Aventura", "Comédia", "Drama")),
            new DemoMovie("O Encouraçado Potemkin", 1925, "14", MovieStatus.READY,
                    "Os marinheiros de um navio de guerra se revoltam contra os oficiais, e a revolta se espalha pela "
                            + "cidade de Odessa.",
                    List.of("Drama")),
            // em rascunho para a demonstração mostrar que só filmes prontos aparecem no catálogo (rn04)
            new DemoMovie("A General", 1926, "L", MovieStatus.DRAFT,
                    "Durante a Guerra Civil americana, um maquinista atravessa as linhas inimigas para recuperar a "
                            + "locomotiva que ama e a moça que ama mais ainda.",
                    List.of("Ação", "Aventura", "Comédia")),
            new DemoMovie("Metropolis", 1927, "12", MovieStatus.READY,
                    "Numa cidade do futuro, os ricos vivem nas torres e os operários movem as máquinas no subsolo, até "
                            + "que o filho do dono da cidade desce até eles.",
                    List.of("Drama", "Ficção científica")),
            new DemoMovie("Um Homem com uma Câmera", 1929, "L", MovieStatus.READY,
                    "Um cinegrafista percorre cidades soviéticas do amanhecer à noite, num filme sem atores nem enredo, "
                            + "feito só de imagens.",
                    List.of("Documentário")),
            new DemoMovie("Big Buck Bunny", 2008, "L", MovieStatus.READY,
                    "Um coelho gigante e pacato decide dar o troco nos três roedores que vivem implicando com os bichos "
                            + "da floresta.",
                    List.of("Animação", "Comédia")),
            new DemoMovie("Caminandes: Llamigos", 2016, "L", MovieStatus.READY,
                    "Na Patagônia gelada, a lhama Koro disputa as últimas frutinhas do inverno com um pinguim tão "
                            + "teimoso quanto ela.",
                    List.of("Animação", "Comédia")),
            new DemoMovie("Hero", 2018, "L", MovieStatus.READY,
                    "Curta de aventura em ritmo de ação, desenhado quadro a quadro com o Grease Pencil, a ferramenta "
                            + "de animação 2D do Blender.",
                    List.of("Animação", "Aventura")),
            new DemoMovie("Sprite Fright", 2021, "12", MovieStatus.READY,
                    "Um grupo de adolescentes acampa numa floresta inglesa e descobre, do pior jeito, que os pequenos "
                            + "seres que vivem ali não gostam de visitas.",
                    List.of("Animação", "Comédia", "Terror")));

    private final MovieRepository movies;
    private final GenreRepository genres;
    private final Clock clock;

    DemoCatalogSeeder(MovieRepository movies, GenreRepository genres, Clock clock) {
        this.movies = movies;
        this.genres = genres;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (DemoMovie demo : DEMO_MOVIES) {
            if (!movies.existsByTitle(demo.title())) {
                movies.save(new Movie(demo.title(), demo.synopsis(), demo.year(), demo.ageRating(), demo.status(),
                        genresNamed(demo.genres()), clock.instant()));
            }
        }
        log.info("filmes de exemplo prontos");
    }

    private Set<Genre> genresNamed(List<String> names) {
        Set<Genre> found = new LinkedHashSet<>();
        for (String name : names) {
            found.add(genres.findByName(name)
                    .orElseThrow(() -> new IllegalStateException("gênero de exemplo ausente na migração: " + name)));
        }
        return found;
    }
}
