package com.streaming.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.streaming.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class DemoUsersSeederIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private DemoUsersSeeder seeder;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void shouldCreateAdminAndRegularUserThatCanLogIn() throws Exception {
        seeder.run(new DefaultApplicationArguments());

        login("admin@streaming.local", "admin12345").andExpect(jsonPath("$.user.role").value("ADMIN"));
        login("usuario@streaming.local", "usuario12345").andExpect(jsonPath("$.user.role").value("USER"));
    }

    @Test
    void shouldNotDuplicateNorResetPasswordsWhenRunningAgain() throws Exception {
        seeder.run(new DefaultApplicationArguments());
        String adminHashBefore = adminHash();

        seeder.run(new DefaultApplicationArguments());

        assertThat(jdbc.queryForObject(
                "select count(*) from users where email in ('admin@streaming.local', 'usuario@streaming.local')",
                Integer.class)).isEqualTo(2);
        assertThat(adminHash()).isEqualTo(adminHashBefore);
    }

    private String adminHash() {
        return jdbc.queryForObject("select password_hash from users where email = 'admin@streaming.local'",
                String.class);
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andExpect(status().isOk());
    }
}
