package com.ema.apigateway.auth.repositories.custom;

import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.interfaces.UserRepositoryCustom;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class UserRepositoryImpl implements UserRepositoryCustom {

    @Override
    public User findUserByEmail(String email) {
        return null;
    }

    @Override
    public User findUserById(UUID id) {
        return null;
    }
}
