package com.streaming.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import com.streaming.catalog.CatalogTestData;
import com.streaming.identity.JwtTestTokens;
import com.streaming.media.internal.FakeTranscoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// a mesma configuração do VideoUploadIntegrationTest, para dividir o contexto do spring
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FakeTranscoder.class})
@TestPropertySource(properties = "streaming.media.max-video-size=1MB")
class CoverUploadIntegrationTest {

    private static final String ADMIN_TOKEN = JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN");
    private static final String USER_TOKEN = JwtTestTokens.valid(2, "usuario@exemplo.com", "USER");
    private static final int FIVE_MB = 5 * 1024 * 1024;

    @Autowired
    private MockMvc mvc;

    @Value("${streaming.media.root}")
    private Path mediaRoot;

    @TempDir
    private Path samples;

    private CatalogTestData data;

    @Autowired
    void setUp(JdbcTemplate jdbc) {
        data = new CatalogTestData(jdbc);
    }

    @BeforeEach
    void clear() {
        data.clear();
        MediaTestSupport.clearMediaRoot(mediaRoot);
    }

    private long movie(String status) {
        return data.movieInState("Filme", status, null, null, null, null, null);
    }

    private ResultActions upload(Object id, byte[] body, String token) throws Exception {
        var request = post("/api/v1/admin/movies/" + id + "/cover")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(body);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(request);
    }

    private byte[] image(String name) throws Exception {
        Path file = name.endsWith(".webp") ? MediaTestSupport.webp(samples, name) : MediaTestSupport.image(samples, name);
        return Files.readAllBytes(file);
    }

    private void expectNoTemporaryLeft() {
        assertThat(MediaTestSupport.tempEntries(mediaRoot)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"capa.jpg, jpg", "capa.png, png", "capa.webp, webp"})
    void shouldSaveEachAcceptedFormat(String name, String extension) throws Exception {
        long id = movie("DRAFT");

        upload(id, image(name), ADMIN_TOKEN).andExpect(status().isNoContent());

        assertThat(mediaRoot.resolve("covers/" + id + "." + extension)).exists();
        assertThat(data.movieRow(id).get("cover_path")).isEqualTo("covers/" + id + "." + extension);
        expectNoTemporaryLeft();
    }

    @Test
    void shouldReplaceACoverOfAnotherFormat() throws Exception {
        long id = movie("READY");

        upload(id, image("capa.png"), ADMIN_TOKEN).andExpect(status().isNoContent());
        upload(id, image("capa.jpg"), ADMIN_TOKEN).andExpect(status().isNoContent());

        assertThat(mediaRoot.resolve("covers/" + id + ".png")).doesNotExist();
        assertThat(mediaRoot.resolve("covers/" + id + ".jpg")).exists();
        mvc.perform(get("/api/v1/admin/movies/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN))
                .andExpect(jsonPath("$.coverUrl").value("/covers/" + id + ".jpg"));
    }

    @Test
    void shouldAcceptACoverWhileConvertingWithoutChangingTheStatus() throws Exception {
        long id = movie("PROCESSING");

        upload(id, image("capa.png"), ADMIN_TOKEN).andExpect(status().isNoContent());

        assertThat(data.movieRow(id).get("status")).isEqualTo("PROCESSING");
    }

    @Test
    void shouldRefuseAPdf() throws Exception {
        long id = movie("DRAFT");

        upload(id, "%PDF-1.7\n%âãÏÓ\n1 0 obj".getBytes(), ADMIN_TOKEN)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Formato de capa não aceito"))
                .andExpect(jsonPath("$.detail").value("Envie uma imagem JPEG, PNG ou WebP."));
        assertThat(data.movieRow(id).get("cover_path")).isNull();
        expectNoTemporaryLeft();
    }

    @Test
    void shouldRefuseTextNamedLikeAnImage() throws Exception {
        long id = movie("DRAFT");
        byte[] text = Files.readAllBytes(MediaTestSupport.text(samples, "capa.jpg", "não sou uma imagem"));

        upload(id, text, ADMIN_TOKEN).andExpect(status().isUnprocessableContent());
    }

    @Test
    void shouldAcceptExactly5Mb() throws Exception {
        long id = movie("DRAFT");
        byte[] padded = Arrays.copyOf(image("capa.png"), FIVE_MB);

        upload(id, padded, ADMIN_TOKEN).andExpect(status().isNoContent());
        assertThat(Files.size(mediaRoot.resolve("covers/" + id + ".png"))).isEqualTo(FIVE_MB);
    }

    @Test
    void shouldRefuseMoreThan5MbKeepingThePreviousCover() throws Exception {
        long id = movie("DRAFT");
        upload(id, image("capa.jpg"), ADMIN_TOKEN).andExpect(status().isNoContent());
        byte[] tooLarge = Arrays.copyOf(image("capa.png"), FIVE_MB + 1);

        upload(id, tooLarge, ADMIN_TOKEN)
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.title").value("Arquivo grande demais"))
                .andExpect(jsonPath("$.detail").value("A capa pode ter no máximo 5 MB."));
        assertThat(data.movieRow(id).get("cover_path")).isEqualTo("covers/" + id + ".jpg");
        assertThat(mediaRoot.resolve("covers/" + id + ".png")).doesNotExist();
        expectNoTemporaryLeft();
    }

    @Test
    void shouldRefuseAnEmptyBody() throws Exception {
        upload(movie("DRAFT"), new byte[0], ADMIN_TOKEN)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Arquivo ausente"));
    }

    @Test
    void shouldAnswer404ForAMissingMovieLeavingNoFile() throws Exception {
        upload(999_999, image("capa.png"), ADMIN_TOKEN).andExpect(status().isNotFound());

        assertThat(mediaRoot.resolve("covers/999999.png")).doesNotExist();
        expectNoTemporaryLeft();
    }

    @Test
    void shouldRequireAnAdmin() throws Exception {
        long id = movie("DRAFT");

        upload(id, image("capa.png"), null).andExpect(status().isUnauthorized());
        upload(id, image("capa.png"), USER_TOKEN).andExpect(status().isForbidden());
        assertThat(data.movieRow(id).get("cover_path")).isNull();
    }
}
