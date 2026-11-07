package com.ema.apigateway.support;

import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.entities.User;
import jakarta.persistence.EntityManager;

import java.util.UUID;

/**
 * Creates users for tests whose rows reference one, such as workflows, refresh tokens and files, so the inserts
 * satisfy the users foreign key in Postgres.
 */
public final class TestUsers {
    private TestUsers() {}

    public static UUID persistUser(EntityManager entityManager) {
        User user = new User("user-" + UUID.randomUUID() + "@example.com", "hashed-password", UserRole.USER);
        entityManager.persist(user);
        entityManager.flush();
        return user.getId();
    }
}
