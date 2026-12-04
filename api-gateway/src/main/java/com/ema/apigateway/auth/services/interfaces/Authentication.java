package com.ema.apigateway.auth.services.interfaces;

import com.ema.apigateway.exceptions.UnauthorizedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

/**
 * Interface for handling user authentication.
 */
public interface Authentication {
    /**
     * Authenticates an access token and returns the authenticated principal.
     *
     * @param accessToken The JWT access token to validate and authenticate.
     *
     * @return An authenticated UsernamePasswordAuthenticationToken containing the user and their authorities.
     *
     * @throws UnauthorizedException If the token is missing, invalid, expired, or the user no longer exists.
     */
    UsernamePasswordAuthenticationToken authenticate(String accessToken);
}
