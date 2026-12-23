package com.nodeshare.presentation.dto;

import com.nodeshare.application.service.AuthService.LoginResult;

/**
 * Bearer token response returned after successful login.
 */
public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn) {

    public static LoginResponse from(LoginResult result) {
        return new LoginResponse(result.accessToken(), result.tokenType(), result.expiresIn());
    }
}
