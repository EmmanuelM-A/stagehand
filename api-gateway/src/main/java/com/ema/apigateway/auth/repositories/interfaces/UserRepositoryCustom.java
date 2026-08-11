package com.ema.apigateway.auth.repositories.interfaces;

import com.ema.apigateway.auth.entities.User;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public interface UserRepositoryCustom {
    User findUserByEmail(@NotNull String email);
    User findUserById(@NotNull UUID id);
}
