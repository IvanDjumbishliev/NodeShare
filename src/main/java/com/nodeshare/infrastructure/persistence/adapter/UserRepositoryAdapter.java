package com.nodeshare.infrastructure.persistence.adapter;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.User;
import com.nodeshare.domain.repository.UserRepository;
import com.nodeshare.infrastructure.persistence.entity.UserEntity;
import com.nodeshare.infrastructure.persistence.mapper.UserEntityMapper;
import com.nodeshare.infrastructure.persistence.repository.JpaUserRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * JPA-backed adapter implementing the {@link UserRepository} domain port.
 */
@Repository
@Transactional(readOnly = true)
public class UserRepositoryAdapter implements UserRepository {

    private final JpaUserRepository jpaUserRepository;
    private final UserEntityMapper mapper;

    public UserRepositoryAdapter(JpaUserRepository jpaUserRepository, UserEntityMapper mapper) {
        this.jpaUserRepository = jpaUserRepository;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public User save(User user) {
        if (user == null) {
            throw new DomainValidationException("User must not be null");
        }
        UserEntity saved = jpaUserRepository.saveAndFlush(mapper.toEntity(user));
        return mapper.toDomain(saved);
    }

    @Override
    public Optional<User> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return jpaUserRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    @Transactional
    public Optional<User> findByIdForUpdate(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return jpaUserRepository.findByIdForUpdate(id).map(mapper::toDomain);
    }

    @Override
    public Optional<User> findByEmail(String normalizedEmail) {
        if (normalizedEmail == null || normalizedEmail.isBlank()) {
            return Optional.empty();
        }
        return jpaUserRepository.findByEmail(User.normalizeEmail(normalizedEmail)).map(mapper::toDomain);
    }

    @Override
    public boolean existsByEmail(String normalizedEmail) {
        if (normalizedEmail == null || normalizedEmail.isBlank()) {
            return false;
        }
        return jpaUserRepository.existsByEmail(User.normalizeEmail(normalizedEmail));
    }
}
