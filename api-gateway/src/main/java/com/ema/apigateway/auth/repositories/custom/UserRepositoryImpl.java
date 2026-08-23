package com.ema.apigateway.auth.repositories.custom;

import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.interfaces.UserRepositoryCustom;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.DatabaseException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Repository
@Transactional
public class UserRepositoryImpl implements UserRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<User> findUserByEmail(String email) {
        try {
            return entityManager.createQuery(
                "SELECT user FROM User user WHERE user.email = :email", User.class
            ).setParameter("email", email).getResultList().stream().findFirst();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a user by email",
                "USER_LOOKUP_FAILED",
                e
            );
        }
    }

    @Override
    public Optional<User> findUserById(UUID id) {
        try {
            return Optional.ofNullable(entityManager.find(User.class, id));
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a user by ID",
                "USER_LOOKUP_FAILED",
                e
            );
        }
    }

    @Override
    public User saveUser(User userData) {
        try {
            entityManager.persist(userData);
            entityManager.flush();
            return userData;
        }  catch (ConstraintViolationException e) {
            throw new ConflictException(
                "A user with these details already exists",
                "USER_ALREADY_EXISTS",
                e
            );
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst saving the user",
                "USER_SAVE_FAILED",
                e
            );
        }
    }
}
