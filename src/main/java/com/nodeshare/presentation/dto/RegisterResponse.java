package com.nodeshare.presentation.dto;

import com.nodeshare.domain.model.User;
import java.math.BigDecimal;

/**
 * Safe public user representation returned after registration (never exposes password hashes).
 */
public record RegisterResponse(
        Long id,
        String email,
        BigDecimal virtualBalance,
        boolean provider,
        boolean customer) {

    public static RegisterResponse from(User user) {
        return new RegisterResponse(
                user.id(),
                user.email(),
                user.virtualBalance(),
                user.isProvider(),
                user.isCustomer());
    }
}
