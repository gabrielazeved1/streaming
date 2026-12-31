package com.streaming.identity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TokenValidationIntegrationTest {

    private static final String ANY_PROTECTED_ROUTE = "/api/v1/qualquer";

    @Autowired
    private MockMvc mvc;

    @Test
    void shouldAuthenticateWithValidToken() throws Exception {
        getWithToken(ANY_PROTECTED_ROUTE, JwtTestTokens.valid(1, "ana@exemplo.com", "USER"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Recurso não encontrado"));
    }

    @Test
    void shouldRejectExpiredToken() throws Exception {
        expectUnauthorized(getWithToken(ANY_PROTECTED_ROUTE, JwtTestTokens.expired(1, "ana@exemplo.com", "USER")));
    }

    @Test
    void shouldRejectTokenSignedWithAnotherKey() throws Exception {
        expectUnauthorized(getWithToken(ANY_PROTECTED_ROUTE,
                JwtTestTokens.signedWithOtherKey(1, "ana@exemplo.com", "USER")));
    }

    @Test
    void shouldRejectMalformedToken() throws Exception {
        expectUnauthorized(getWithToken(ANY_PROTECTED_ROUTE, "abc"));
    }

    @Test
    void shouldIgnoreExpiredTokenOnPublicHealthAndDocs() throws Exception {
        String expired = JwtTestTokens.expired(1, "ana@exemplo.com", "USER");
        getWithToken("/actuator/health", expired).andExpect(status().isOk());
        getWithToken("/v3/api-docs", expired).andExpect(status().isOk());
    }

    // o nginx transforma qualquer resposta diferente de 2xx, 401 e 403 em 500 no auth_request de /videos/
    @Test
    void shouldDenyInternalRoutesToAnyLoggedInPersonUntilPlaybackExists() throws Exception {
        getWithToken("/internal/video-access", JwtTestTokens.valid(1, "admin@exemplo.com", "ADMIN"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Acesso negado"));
    }

    private ResultActions getWithToken(String path, String token) throws Exception {
        return mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private static void expectUnauthorized(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Não autenticado"));
    }
}
