package com.ema.apigateway.auth.services.interfaces;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;

public interface Authentication {
    public void authenticate(HttpServletRequest request) throws ServletException, IOException;
}
