package com.nodeshare.application.service;

import com.nodeshare.application.exception.InvalidCredentialsException;
import com.nodeshare.application.port.PasswordHasher;
import com.nodeshare.application.port.TokenProvider;
import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.DuplicateResourceException;
import com.nodeshare.domain.model.User;
import com.nodeshare.domain.repository.UserRepository;
import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Application service handling user registration and credential-based authentication.
 */
@Service
public class AuthService {

    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email or password";

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final TokenProvider tokenProvider;
    private final BigDecimal signupCredit;

    public AuthService(
            UserRepository userRepository,
            PasswordHasher passwordHasher,
            TokenProvider tokenProvider,
            @Value("${nodeshare.billing.signup-credit:0}") BigDecimal signupCredit) {
        if (signupCredit == null || signupCredit.signum() < 0) {
            throw new DomainValidationException("Signup credit must be non-negative");
        }
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.tokenProvider = tokenProvider;
        this.signupCredit = signupCredit;
    }

    /**
     * Registers a new user with both provider and customer capabilities enabled.
     *
     * @param email the raw email address
     * @param rawPassword the plain-text password
     * @return the persisted user
     */
    public User register(String email, String rawPassword) {
        String normalizedEmail = User.normalizeEmail(email);
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("A user with this email already exists");
        }
        String passwordHash = passwordHasher.hash(rawPassword);
        User newUser = User.register(normalizedEmail, passwordHash, signupCredit);
        return userRepository.save(newUser);
    }

    /**
     * Authenticates a user by email and password and issues a bearer token.
     *
     * @param email the raw email address
     * @param rawPassword the plain-text password
     * @return the issued token and lifetime
     */
    public LoginResult login(String email, String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new InvalidCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }
        String normalizedEmail;
        try {
            normalizedEmail = User.normalizeEmail(email);
        } catch (DomainValidationException ex) {
            throw new InvalidCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        User user = userRepository
                .findByEmail(normalizedEmail)
                .orElseThrow(() -> new InvalidCredentialsException(INVALID_CREDENTIALS_MESSAGE));

        if (!passwordHasher.matches(rawPassword, user.passwordHash())) {
            throw new InvalidCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        String token = tokenProvider.generateToken(user);
        return new LoginResult(token, "Bearer", tokenProvider.expirationSeconds());
    }

    /**
     * Issued authentication token payload.
     *
     * @param accessToken the compact bearer JWT
     * @param tokenType the token scheme (Bearer)
     * @param expiresIn token lifetime in seconds
     */
    public record LoginResult(String accessToken, String tokenType, long expiresIn) {
    }
}
