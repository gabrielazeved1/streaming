package com.streaming;

import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    // um único container para todos os contextos de teste
    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer(DockerImageName.parse("postgres:17.12-alpine3.24"));

    // a chave nasce a cada execução, nada fica versionado
    private static final String JWT_SECRET = UUID.randomUUID() + "-" + UUID.randomUUID();

    @Bean(destroyMethod = "")
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return POSTGRES;
    }

    @Bean
    static DynamicPropertyRegistrar jwtSecretRegistrar() {
        return registry -> registry.add("streaming.security.jwt.secret", () -> JWT_SECRET);
    }
}
