package com.ema.apigateway.auth.repositories.interfaces;

import com.ema.apigateway.auth.entities.User;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Optional;
import java.util.UUID;

public interface UserRepositoryCustom {
    Optional<User> findUserByEmail(@NotBlank String email);
    Optional<User> findUserById(@NotNull UUID userId);
    User saveUser(@NotNull User userData);
}
