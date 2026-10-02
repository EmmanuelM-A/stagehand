package com.ema.apigateway.auth.services;

import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.InternalServerException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

@Service
@Validated
public class TokenService {

    public String hashToken(@NotNull @NotBlank String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new InternalServerException(
                "SHA-256 algorithm is not available",
                "SHA256_NOT_AVAILABLE",
                e
            );
        }
    }
}
