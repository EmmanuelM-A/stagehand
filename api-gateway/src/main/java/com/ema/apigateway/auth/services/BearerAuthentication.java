package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.domain.AuthenticatedUser;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.auth.services.interfaces.Authentication;
import com.ema.apigateway.exceptions.UnauthorizedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * NOTE: The cost of this operation is one DB query per request, which is not ideal!
 * NOTE: Consider adding a short-lived cache if load grows, but be careful with cache invalidation when users are
 * NOTE: deleted or roles change.
 */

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

        User user = userRepository.findUserById(payload.userId())
            .orElseThrow(() -> new UnauthorizedException(
                "The user stored in the access token cannot be found",
                "USER_NOT_FOUND"
            ));

        AuthenticatedUser authUser = new AuthenticatedUser(
            user.getId(),
            user.getEmail(),
            user.getRole()
        );

        return new UsernamePasswordAuthenticationToken(
            authUser,
            null,
            List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
    }
}
