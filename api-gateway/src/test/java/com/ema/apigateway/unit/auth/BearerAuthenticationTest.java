package com.ema.apigateway.unit.auth;

import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.domain.AuthenticatedUser;
import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.auth.services.BearerAuthentication;
import com.ema.apigateway.auth.services.JwtService;
import com.ema.apigateway.exceptions.ApiException;
import com.ema.apigateway.exceptions.UnauthorizedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class BearerAuthenticationTest {

    private static final String ACCESS_TOKEN = "valid.access.token";

    @Mock
    private JwtService jwtService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private User user;

    @InjectMocks
    private BearerAuthentication bearerAuthentication;

    private void givenStoredUser(UUID userId, String email, UserRole role) {
        given(user.getId()).willReturn(userId);
        given(user.getEmail()).willReturn(email);
        given(user.getRole()).willReturn(role);
        given(userRepository.findUserById(userId)).willReturn(Optional.of(user));
    }

    @Test
    void should_authenticate_and_return_token_with_user_principal() {
        UUID userId = UUID.randomUUID();
        given(jwtService.verifyAccessToken(ACCESS_TOKEN))
                .willReturn(new AccessTokenPayload(userId, UserRole.USER, "user@example.com"));
        givenStoredUser(userId, "user@example.com", UserRole.USER);

        UsernamePasswordAuthenticationToken result = bearerAuthentication.authenticate(ACCESS_TOKEN);

        assertThat(result).isNotNull();
        assertThat(result.isAuthenticated()).isTrue();
        assertThat(result.getCredentials()).isNull();
        assertThat(result.getPrincipal())
                .usingRecursiveComparison()
                .isEqualTo(new AuthenticatedUser(userId, "user@example.com", UserRole.USER));
    }

    @Test
    void should_grant_role_authority_matching_stored_user_role() {
        UUID userId = UUID.randomUUID();
        given(jwtService.verifyAccessToken(ACCESS_TOKEN))
                .willReturn(new AccessTokenPayload(userId, UserRole.ADMIN, "admin@example.com"));
        givenStoredUser(userId, "admin@example.com", UserRole.ADMIN);

        UsernamePasswordAuthenticationToken result = bearerAuthentication.authenticate(ACCESS_TOKEN);

        assertThat(result.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_ADMIN");
    }

    @Test
    void should_use_stored_role_instead_of_token_role_when_they_differ() {
        UUID userId = UUID.randomUUID();
        given(jwtService.verifyAccessToken(ACCESS_TOKEN))
                .willReturn(new AccessTokenPayload(userId, UserRole.ADMIN, "user@example.com"));
        givenStoredUser(userId, "user@example.com", UserRole.USER);

        UsernamePasswordAuthenticationToken result = bearerAuthentication.authenticate(ACCESS_TOKEN);

        assertThat(result.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_USER");
    }

    @Test
    void should_look_up_user_by_id_from_token_payload() {
        UUID userId = UUID.randomUUID();
        given(jwtService.verifyAccessToken(ACCESS_TOKEN))
                .willReturn(new AccessTokenPayload(userId, UserRole.USER, "user@example.com"));
        givenStoredUser(userId, "user@example.com", UserRole.USER);

        bearerAuthentication.authenticate(ACCESS_TOKEN);

        then(userRepository).should().findUserById(userId);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_is_null() {
        assertThatThrownBy(() -> bearerAuthentication.authenticate(null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(jwtService, userRepository);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_is_empty() {
        assertThatThrownBy(() -> bearerAuthentication.authenticate(""))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(jwtService, userRepository);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_is_whitespace() {
        assertThatThrownBy(() -> bearerAuthentication.authenticate("   "))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(jwtService, userRepository);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_verification_fails() {
        given(jwtService.verifyAccessToken(ACCESS_TOKEN))
                .willThrow(new UnauthorizedException("Invalid token", "INVALID_JWT_TOKEN"));

        assertThatThrownBy(() -> bearerAuthentication.authenticate(ACCESS_TOKEN))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(userRepository);
    }

    @Test
    void should_throw_unauthorized_status_when_user_is_not_found() {
        UUID userId = UUID.randomUUID();
        given(jwtService.verifyAccessToken(ACCESS_TOKEN))
                .willReturn(new AccessTokenPayload(userId, UserRole.USER, "user@example.com"));
        given(userRepository.findUserById(userId)).willReturn(Optional.empty());

        assertThatThrownBy(() -> bearerAuthentication.authenticate(ACCESS_TOKEN))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}