package com.streaming.identity.internal;

import java.util.Locale;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AuthService {

    private static final String EMAIL_UNIQUE_CONSTRAINT = "users_email_key";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final String dummyHash;

    AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.dummyHash = passwordEncoder.encode("senha-que-nenhuma-conta-usa");
    }

    @Transactional
    AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }
        var user = new User(request.name(), email, passwordEncoder.encode(request.password()), Role.USER);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            // dois cadastros simultâneos passam pela consulta acima, e só a restrição do banco segura o segundo
            if (violates(exception, EMAIL_UNIQUE_CONSTRAINT)) {
                throw new EmailAlreadyRegisteredException();
            }
            throw exception;
        }
        return tokenService.issue(user);
    }

    @Transactional(readOnly = true)
    AuthResponse login(LoginRequest request) {
        var user = users.findByEmail(normalizeEmail(request.email()));
        if (user.isEmpty()) {
            // compara mesmo assim para o e-mail inexistente custar o mesmo tempo que a senha errada (RN03)
            passwordEncoder.matches(request.password(), dummyHash);
            throw new InvalidCredentialsException();
        }
        if (!passwordEncoder.matches(request.password(), user.get().getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        return tokenService.issue(user.get());
    }

    @Transactional(readOnly = true)
    UserResponse me(long id) {
        return users.findById(id)
                .map(UserResponse::from)
                .orElseThrow(() -> new InsufficientAuthenticationException("a conta do token não existe mais"));
    }

    static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static boolean violates(DataIntegrityViolationException exception, String constraint) {
        return exception.getCause() instanceof ConstraintViolationException violation
                && constraint.equals(violation.getConstraintName());
    }
}
