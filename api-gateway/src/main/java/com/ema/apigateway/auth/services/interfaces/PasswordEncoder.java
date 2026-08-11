package com.ema.apigateway.auth.services.interfaces;

public interface PasswordEncoder {
    public String encode(String password);

    /**
     * Compares two passwords to determine if they match or not.
     *
     * @param rawPassword The plain text password
     * @param encodedPassword The hashed password
     * @return true if the passwords match, false otherwise
     */
    public boolean matches(String rawPassword, String encodedPassword);
}
