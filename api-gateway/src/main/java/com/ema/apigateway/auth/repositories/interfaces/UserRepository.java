package com.ema.apigateway.auth.repositories.interfaces;

import com.ema.apigateway.auth.entities.User;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    public User findUserByEmail(@NotNull String email);
}
