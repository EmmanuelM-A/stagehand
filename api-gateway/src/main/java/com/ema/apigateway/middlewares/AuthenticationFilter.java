package com.ema.apigateway.middlewares;

import com.ema.apigateway.auth.services.interfaces.Authentication;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Component
public class AuthenticationFilter extends OncePerRequestFilter {
    private final Authentication authentication;
    private final HandlerExceptionResolver resolver;

    public AuthenticationFilter(
        Authentication authentication,
        @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver
    ) {
        this.authentication = authentication;
        this.resolver = resolver;
    }

    @Override
    protected void doFilterInternal(
        @NonNull HttpServletRequest request,
        @NonNull HttpServletResponse response,
        @NonNull FilterChain filterChain
    ) {
        try {
            authentication.authenticate(request);
            filterChain.doFilter(request, response);
        } catch (Exception ex) {
            resolver.resolveException(request, response, null, ex);
        }
    }
}
