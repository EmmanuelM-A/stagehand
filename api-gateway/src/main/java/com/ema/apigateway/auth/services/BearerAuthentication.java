package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.auth.services.interfaces.Authentication;
import com.ema.apigateway.exceptions.UnauthorizedException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class BearerAuthentication implements Authentication {

    private final JwtService jwtService;
    private final UserRepository userRepository;

    public BearerAuthentication(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    public void authenticate(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");

        if(authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new UnauthorizedException(
                "Invalid Bearer Authorization header",
                "INVALID_AUTHORIZATION_HEADER"
            );
        }

        String accessToken = authHeader.substring(7);

        AccessTokenPayload payload = jwtService.verifyAccessToken(accessToken);

        Optional<User> dbUser = userRepository.findById(payload.userId());

        if(dbUser.isEmpty()) {
            throw new UnauthorizedException("The user with the provided id cannot be found", "USER_NOT_FOUND");
        }

        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
            dbUser.get(),
            null,
            List.of(new SimpleGrantedAuthority("ROLE_" + dbUser.get().getRole()))
        );

        SecurityContextHolder.getContext().setAuthentication(authToken);
    }
}
