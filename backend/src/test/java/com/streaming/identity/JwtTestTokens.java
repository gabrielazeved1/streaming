package com.streaming.identity;

import com.streaming.TestcontainersConfiguration;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

public final class JwtTestTokens {

    private static final JwtEncoder ENCODER = encoderFor(TestcontainersConfiguration.JWT_SECRET);
    private static final JwtEncoder OTHER_KEY_ENCODER = encoderFor("outra-chave-que-nao-e-a-da-aplicacao-1234567890");

    private JwtTestTokens() {
    }

    public static String valid(long id, String email, String role) {
        Instant now = Instant.now();
        return encode(ENCODER, id, email, role, now, now.plus(Duration.ofHours(4)));
    }

    // uma hora no passado para vencer a tolerância de 60 s do validador
    public static String expired(long id, String email, String role) {
        Instant issuedAt = Instant.now().minus(Duration.ofHours(5));
        return encode(ENCODER, id, email, role, issuedAt, issuedAt.plus(Duration.ofHours(4)));
    }

    public static String signedWithOtherKey(long id, String email, String role) {
        Instant now = Instant.now();
        return encode(OTHER_KEY_ENCODER, id, email, role, now, now.plus(Duration.ofHours(4)));
    }

    private static JwtEncoder encoderFor(String secret) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build();
    }

    private static String encode(JwtEncoder encoder, long id, String email, String role, Instant issuedAt,
            Instant expiresAt) {
        var claims = JwtClaimsSet.builder()
                .subject(Long.toString(id))
                .claim("email", email)
                .claim("role", role)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
