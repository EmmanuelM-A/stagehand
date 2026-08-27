package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.auth.services.interfaces.Authentication;
import com.ema.apigateway.exceptions.UnauthorizedException;
import com.ema.apigateway.exceptions.UnprocessableEntityException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Component
public class BearerAuthentication implements Authentication {
    private final JwtService jwtService;
    private final UserRepository userRepository;

    public BearerAuthentication(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    public UsernamePasswordAuthenticationToken authenticate(String accessToken) {
        if(accessToken == null || accessToken.isBlank()) {
            throw new UnauthorizedException(
                "No access token provided",
                "ACCESS_TOKEN_REQUIRED"
            );
        }

        AccessTokenPayload payload = jwtService.verifyAccessToken(accessToken);

        Optional<User> dbUser = userRepository.findById(payload.userId());

        if(dbUser.isEmpty()) {
            throw new UnauthorizedException("The user stored in the access token cannot be found", "USER_NOT_FOUND");
        }

        return new UsernamePasswordAuthenticationToken(
            dbUser.get(),
            null,
            List.of(new SimpleGrantedAuthority("ROLE_" + dbUser.get().getRole()))
        );
    }
}
