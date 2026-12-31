package com.streaming.identity.internal;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// credenciais públicas de demonstração, documentadas no README; só existem no perfil dev
@Component
@Profile("dev")
class DemoUsersSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoUsersSeeder.class);

    private record DemoUser(String name, String email, String password, Role role) {
    }

    private static final List<DemoUser> DEMO_USERS = List.of(
            new DemoUser("Administrador", "admin@streaming.local", "admin12345", Role.ADMIN),
            new DemoUser("Usuário de exemplo", "usuario@streaming.local", "usuario12345", Role.USER));

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    DemoUsersSeeder(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (DemoUser demo : DEMO_USERS) {
            if (!users.existsByEmail(demo.email())) {
                users.save(new User(demo.name(), demo.email(), passwordEncoder.encode(demo.password()), demo.role()));
            }
        }
        log.info("usuários de exemplo prontos");
    }
}
