package com.streaming;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.identity.JwtTestTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// a regra vale pelo prefixo, inclusive para rotas de admin que não existem (FR-016)
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminAuthorizationIntegrationTest {

    private static final String USER_TOKEN = JwtTestTokens.valid(2, "usuario@exemplo.com", "USER");
    private static final String ADMIN_TOKEN = JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN");

    @Autowired
    private MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/admin/qualquer", "/api/v1/admin/movies"})
    void shouldAskForLoginWithoutToken(String path) throws Exception {
        mvc.perform(get(path))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Não autenticado"));
        mvc.perform(post(path)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/admin/qualquer", "/api/v1/admin/movies"})
    void shouldDenyRegularUser(String path) throws Exception {
        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {get(path), post(path)}) {
            mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + USER_TOKEN))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.title").value("Acesso negado"))
                    .andExpect(jsonPath("$.instance").value(path));
        }
    }

    @Test
    void shouldLetAdminPassAuthorizationOnAnUnknownAdminRoute() throws Exception {
        String path = "/api/v1/admin/qualquer";
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Recurso não encontrado"));

        // o spring responde 405 a post sem rota; o que importa é ter passado da autorização
        int status = mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN))
                .andReturn().getResponse().getStatus();
        assertThat(status).isNotIn(401, 403);
    }

    @Test
    void shouldLetAdminReachTheMovieList() throws Exception {
        String path = "/api/v1/admin/movies";
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN))
                .andExpect(status().isOk());

        // sem corpo o cadastro responde 400; o que importa é ter passado da autorização
        int status = mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN))
                .andReturn().getResponse().getStatus();
        assertThat(status).isNotIn(401, 403);
    }
}
