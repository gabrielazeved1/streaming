package com.streaming.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.streaming.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AuthServiceTest {

    private static final String PASSWORD = "segredo123";

    @Autowired
    private AuthService service;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ApplicationContext context;

    @BeforeEach
    void cleanUsers() {
        jdbc.update("delete from users");
    }

    @Test
    void shouldStoreEmailTrimmedAndLowercase() {
        service.register(new RegisterRequest("Ana", "  Ana@Exemplo.COM ", PASSWORD));

        assertThat(users.findByEmail("ana@exemplo.com")).isPresent();
    }

    @Test
    void shouldRejectSameEmailIgnoringCaseAndSpaces() {
        service.register(new RegisterRequest("Ana", "ana@exemplo.com", PASSWORD));

        assertThatThrownBy(() -> service.register(new RegisterRequest("Outra Ana", " ANA@exemplo.com", PASSWORD)))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    void shouldStoreOnlyBcryptHashOfPassword() {
        service.register(new RegisterRequest("Ana", "ana@exemplo.com", PASSWORD));

        String hash = users.findByEmail("ana@exemplo.com").orElseThrow().getPasswordHash();
        assertThat(hash).startsWith("$2").isNotEqualTo(PASSWORD).doesNotContain(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
    }

    @Test
    void shouldAlwaysCreateUserRole() {
        var response = service.register(new RegisterRequest("Ana", "ana@exemplo.com", PASSWORD));

        assertThat(response.user().role()).isEqualTo("USER");
        assertThat(users.findByEmail("ana@exemplo.com").orElseThrow().getRole()).isEqualTo(Role.USER);
    }

    @Test
    void shouldLoginIgnoringCaseAndSpacesInEmail() {
        service.register(new RegisterRequest("Ana", "ana@exemplo.com", PASSWORD));

        var response = service.login(new LoginRequest("  ANA@Exemplo.com ", PASSWORD));

        assertThat(response.user().email()).isEqualTo("ana@exemplo.com");
        assertThat(response.accessToken()).isNotBlank();
    }

    @Test
    void shouldGiveTheSameErrorForUnknownEmailAndWrongPassword() {
        service.register(new RegisterRequest("Ana", "ana@exemplo.com", PASSWORD));

        assertThatThrownBy(() -> service.login(new LoginRequest("ninguem@exemplo.com", PASSWORD)))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> service.login(new LoginRequest("ana@exemplo.com", "senha-errada")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    // os testes não usam o perfil dev, então os usuários de exemplo não podem nascer aqui (FR-023)
    @Test
    void shouldNotSeedDemoUsersOutsideDevProfile() {
        assertThat(context.getBeanProvider(DemoUsersSeeder.class).getIfAvailable()).isNull();
    }
}
