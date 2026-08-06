package com.ema.apigateway.auth.repositories.interfaces;

import com.ema.apigateway.auth.entities.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
}
