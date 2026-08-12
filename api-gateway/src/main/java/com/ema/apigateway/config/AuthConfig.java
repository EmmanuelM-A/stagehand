package com.ema.apigateway.config;

import com.ema.apigateway.auth.services.BCryptEncoder;
import com.ema.apigateway.auth.services.interfaces.PasswordEncoder;
import com.ema.apigateway.middlewares.AuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class AuthConfig {

    private final AuthenticationFilter authenticationFilter;
    private final String[] allowedAuthRoutes;

    public AuthConfig(AuthenticationFilter authenticationFilter) {
        this.authenticationFilter = authenticationFilter;
        this.allowedAuthRoutes = new String[]{
            "api/v1/auth/register", "api/v1/auth/login", "api/v1/auth/logout", "api/v1/auth/refresh-token"
        };
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(
                sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(allowedAuthRoutes).permitAll()
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated()
            )
            .addFilterBefore(authenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

}
