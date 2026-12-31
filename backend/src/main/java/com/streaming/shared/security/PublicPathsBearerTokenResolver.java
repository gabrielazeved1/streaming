package com.streaming.shared.security;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;

// sem isso um token vencido no navegador daria 401 até no login, e a pessoa não conseguiria entrar de novo
@Component
class PublicPathsBearerTokenResolver implements BearerTokenResolver {

    static final RequestMatcher PUBLIC_PATHS = new OrRequestMatcher(
            pathPattern(HttpMethod.POST, "/api/v1/auth/register"),
            pathPattern(HttpMethod.POST, "/api/v1/auth/login"),
            pathPattern("/actuator/health"),
            pathPattern("/v3/api-docs/**"),
            pathPattern("/swagger-ui/**"),
            pathPattern("/swagger-ui.html"));

    private final DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();

    @Override
    public String resolve(HttpServletRequest request) {
        return PUBLIC_PATHS.matches(request) ? null : delegate.resolve(request);
    }
}
