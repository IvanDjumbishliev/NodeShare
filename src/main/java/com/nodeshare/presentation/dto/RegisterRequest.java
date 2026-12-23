package com.nodeshare.presentation.dto;

import com.nodeshare.domain.model.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for {@code POST /api/auth/register}.
 */
public record RegisterRequest(
        @NotBlank(message = "Email must not be blank")
        @Email(message = "Email must be a valid email address")
        @Size(max = User.MAX_EMAIL_LENGTH, message = "Email must not exceed " + User.MAX_EMAIL_LENGTH + " characters")
        String email,

        @NotBlank(message = "Password must not be blank")
        @BcryptPasswordSize
        String password) {

    public RegisterRequest {
        email = email != null ? email.trim() : null;
    }
}
