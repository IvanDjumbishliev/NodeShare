package com.nodeshare.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nodeshare.application.exception.InvalidCredentialsException;
import com.nodeshare.application.port.PasswordHasher;
import com.nodeshare.application.port.TokenProvider;
import com.nodeshare.application.service.AuthService.LoginResult;
import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.DuplicateResourceException;
import com.nodeshare.domain.model.User;
import com.nodeshare.domain.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link AuthService} covering signup credit configuration and credential checks.
 */
class AuthServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordHasher passwordHasher = mock(PasswordHasher.class);
    private final TokenProvider tokenProvider = mock(TokenProvider.class);

    @Test
    void registersUserWithConfiguredSignupCreditAndBothCapabilities() {
        AuthService service = new AuthService(
                userRepository, passwordHasher, tokenProvider, new BigDecimal("100.00"));
        when(userRepository.existsByEmail("demo@nodeshare.test")).thenReturn(false);
        when(passwordHasher.hash("S3cureP@ssw0rd!")).thenReturn("$2a$10$hashed");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User input = invocation.getArgument(0);
            return User.reconstitute(
                    1L,
                    input.email(),
                    input.passwordHash(),
                    input.virtualBalance(),
                    input.isProvider(),
                    input.isCustomer());
        });

        User registered = service.register("  Demo@NodeShare.test ", "S3cureP@ssw0rd!");

        assertThat(registered.email()).isEqualTo("demo@nodeshare.test");
        assertThat(registered.virtualBalance()).isEqualByComparingTo("100.00");
        assertThat(registered.isProvider()).isTrue();
        assertThat(registered.isCustomer()).isTrue();
        verify(userRepository).save(any(User.class));
    }

    @Test
    void rejectsNegativeSignupCreditDuplicateEmailAndBadCredentials() {
        assertThrows(
                DomainValidationException.class,
                () -> new AuthService(userRepository, passwordHasher, tokenProvider, new BigDecimal("-1.00")));

        AuthService service = new AuthService(userRepository, passwordHasher, tokenProvider, BigDecimal.ZERO);
        when(userRepository.existsByEmail("taken@nodeshare.test")).thenReturn(true);
        assertThrows(
                DuplicateResourceException.class,
                () -> service.register("taken@nodeshare.test", "S3cureP@ssw0rd!"));

        User existing = User.reconstitute(
                4L, "user@nodeshare.test", "$2a$10$hash", BigDecimal.ZERO, true, true);
        when(userRepository.findByEmail("user@nodeshare.test")).thenReturn(Optional.of(existing));
        when(passwordHasher.matches("good", "$2a$10$hash")).thenReturn(true);
        when(passwordHasher.matches("bad", "$2a$10$hash")).thenReturn(false);
        when(tokenProvider.generateToken(existing)).thenReturn("jwt-token");
        when(tokenProvider.expirationSeconds()).thenReturn(3600L);

        LoginResult result = service.login("USER@nodeshare.test", "good");
        assertThat(result).isEqualTo(new LoginResult("jwt-token", "Bearer", 3600L));

        assertThrows(InvalidCredentialsException.class, () -> service.login("user@nodeshare.test", "bad"));
        assertThrows(InvalidCredentialsException.class, () -> service.login("unknown@nodeshare.test", "good"));
    }
}
