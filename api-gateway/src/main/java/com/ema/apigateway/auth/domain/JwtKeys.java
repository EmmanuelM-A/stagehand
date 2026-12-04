package com.ema.apigateway.auth.domain;

import javax.crypto.SecretKey;

public record JwtKeys(SecretKey accessTokenKey, SecretKey refreshTokenKey) {
}
