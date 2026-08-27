package com.ema.apigateway.auth.services.interfaces;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;

/**
 * Interface for handling user authentication.
 */
public interface Authentication {
    /**
     * Authenticates the user based on the provided HTTP request.
     *
     * @param request The HTTP request containing authentication details
     * @throws ServletException If an authentication error occurs
     * @throws IOException If an I/O error occurs during authentication
     */
    void authenticate(HttpServletRequest request) throws ServletException, IOException;
}
