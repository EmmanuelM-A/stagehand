package com.ema.apigateway.auth.services.interfaces;

/**
 * Interface for encoding and verifying passwords.
 */
public interface PasswordEncoder {
    /**
     * Encodes the provided password using a secure hashing algorithm.
     *
     * @param password The plain text password to be encoded
     * @return The hashed representation of the password
     */
    String encode(String password);

    /**
     * Compares two passwords to determine if they match or not.
     *
     * @param rawPassword The plain text password
     * @param encodedPassword The hashed password
     * @return true if the passwords match, false otherwise
     */
    boolean matches(String rawPassword, String encodedPassword);
}
