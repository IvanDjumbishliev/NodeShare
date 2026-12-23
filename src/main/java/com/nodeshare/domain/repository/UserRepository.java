package com.nodeshare.domain.repository;

import com.nodeshare.domain.model.User;
import java.util.Optional;

/**
 * Persistence port for {@link User} aggregates.
 */
public interface UserRepository {

    /**
     * Inserts or updates a user.
     *
     * @param user the user to persist
     * @return the persisted user, including its generated identifier
     */
    User save(User user);

    /**
     * Finds a user by identifier.
     *
     * @param id the user identifier
     * @return the user, or empty if none exists
     */
    Optional<User> findById(Long id);

    /**
     * Finds a user by identifier and locks the row for the rest of the caller's active transaction.
     * Reloads committed state even if the row was read earlier in the transaction.
     *
     * @param id the user identifier
     * @return the locked user, or empty if none exists
     */
    Optional<User> findByIdForUpdate(Long id);

    /**
     * Finds a user by normalized e-mail address.
     *
     * @param normalizedEmail the e-mail address as returned by {@link User#normalizeEmail(String)}
     * @return the user, or empty if none exists
     */
    Optional<User> findByEmail(String normalizedEmail);

    /**
     * Tells whether a user with the normalized e-mail address exists.
     *
     * @param normalizedEmail the e-mail address as returned by {@link User#normalizeEmail(String)}
     * @return {@code true} if a user exists
     */
    boolean existsByEmail(String normalizedEmail);
}
