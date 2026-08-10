package com.ema.apigateway.auth.services;

public interface PasswordEncoder {
    public String encode(String password);
    public boolean compare(String savedPassword, String providedPassword);
}
