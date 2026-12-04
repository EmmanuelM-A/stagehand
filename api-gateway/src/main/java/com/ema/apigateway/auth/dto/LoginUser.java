package com.ema.apigateway.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginUser(
    @NotBlank(message = "Email is required")
    String email,

    @NotBlank(message = "Password is required")
    String password
) {
}
