package com.ema.apigateway.auth.services;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public class BCryptEncoder implements PasswordEncoder {

    private final BCryptPasswordEncoder encoder;

    public BCryptEncoder() {
        this.encoder = new BCryptPasswordEncoder(12);
    }

    @Override
    public String encode(String password) {
        return encoder.encode(password);
    }

    public boolean compare(String savedPassword, String providedPassword) {
        return encoder.matches(providedPassword, savedPassword);
    }
}
