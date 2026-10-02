package com.ema.apigateway.auth.services;

import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.InternalServerException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

@Service
public class TokenService {

    public String hashToken(String token) {
        if(token == null || token.isBlank()) {
            throw new BadRequestException(
                "Token cannot be null or blank",
                "INVALID_TOKEN_PROVIDED"
            );
        }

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
