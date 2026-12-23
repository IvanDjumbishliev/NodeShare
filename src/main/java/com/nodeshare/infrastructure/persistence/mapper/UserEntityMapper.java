package com.nodeshare.infrastructure.persistence.mapper;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.User;
import com.nodeshare.infrastructure.persistence.entity.UserEntity;
import org.springframework.stereotype.Component;

/**
 * Maps between pure {@link User} domain aggregates and {@link UserEntity} JPA records.
 */
@Component
public final class UserEntityMapper {

    public UserEntityMapper() {
    }

    public UserEntity toEntity(User user) {
        if (user == null) {
            throw new DomainValidationException("User must not be null");
        }
        UserEntity entity = new UserEntity();
        entity.setId(user.id());
        copyToEntity(user, entity);
        return entity;
    }

    public void copyToEntity(User user, UserEntity target) {
        if (user == null || target == null) {
            throw new DomainValidationException("User and target entity must not be null");
        }
        target.setEmail(user.email());
        target.setPasswordHash(user.passwordHash());
        target.setVirtualBalance(user.virtualBalance());
        target.setProvider(user.isProvider());
        target.setCustomer(user.isCustomer());
    }

    public User toDomain(UserEntity entity) {
        if (entity == null) {
            throw new DomainValidationException("UserEntity must not be null");
        }
        return User.reconstitute(
                entity.getId(),
                entity.getEmail(),
                entity.getPasswordHash(),
                entity.getVirtualBalance(),
                entity.isProvider(),
                entity.isCustomer());
    }
}
