package com.ema.apigateway.auth.repositories.custom;

import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.interfaces.UserRepositoryCustom;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.DatabaseException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Optional;
import java.util.UUID;

@Repository
@Validated
public class UserRepositoryImpl implements UserRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<User> findUserByEmail(String email) {
        try {
            return entityManager.createQuery(
                "SELECT user FROM User user WHERE user.email = :email", User.class
            ).setParameter("email", email)
                .setMaxResults(1)
                .getResultList()
                .stream()
                .findFirst();
        } catch (PersistenceException e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a user by email",
                "USER_LOOKUP_ERROR",
                e
            );
        }
    }

    @Override
    public Optional<User> findUserById(UUID userId) {
        try {
            return Optional.ofNullable(entityManager.find(User.class, userId));
        } catch (PersistenceException e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a user by ID",
                "USER_LOOKUP_ERROR",
                e
            );
        }
    }

    @Override
    @Transactional
    public User saveUser(User userData) {
        try {
            entityManager.persist(userData);
            entityManager.flush();
            return userData;
        } catch (PersistenceException e) {
            if(e.getCause() instanceof ConstraintViolationException) {
                throw new ConflictException(
                    "Unable to save the user due to a constraint violation",
                    "USER_SAVE_CONFLICT",
                    e
                );
            }

            throw new DatabaseException(
                "An error occurred whilst saving the user",
                "USER_SAVE_ERROR",
                e
            );
        }
    }
}
