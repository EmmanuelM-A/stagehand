package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.services.interfaces.PasswordEncoder;
import com.ema.apigateway.exceptions.UnprocessableEntityException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public class BCryptEncoder implements PasswordEncoder {

    private final BCryptPasswordEncoder encoder;

    public BCryptEncoder(int strength) {
        this.encoder = new BCryptPasswordEncoder(strength);
    }

    public BCryptEncoder() {
        this.encoder = new BCryptPasswordEncoder(12);
    }

    @Override
    public String encode(String password) {
        if(password == null || password.isBlank()) {
            throw new UnprocessableEntityException(
                "Password cannot be null or blank",
                "INVALID_PASSWORD"
            );
        }
        return encoder.encode(password);
    }

    @Override
    public boolean matches(String rawPassword, String encodedPassword) {
        if(rawPassword == null || encodedPassword == null) return false;
        return encoder.matches(rawPassword, encodedPassword);
    }
}
