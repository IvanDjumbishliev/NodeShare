package com.nodeshare.infrastructure.persistence.adapter;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;

final class PersistenceSupport {

    private static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

    private PersistenceSupport() {
    }

    static <T> Optional<T> findFreshForUpdate(EntityManager entityManager, Class<T> type, Long id) {
        T entity = entityManager.find(type, id);
        if (entity == null) {
            return Optional.empty();
        }
        // A locking lookup alone can return the entity already cached in this persistence context.
        entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
        return Optional.of(entity);
    }

    static boolean violatesUniqueConstraint(Throwable failure, String constraintName) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && UNIQUE_VIOLATION_SQL_STATE.equals(violation.getSQLState())
                    && constraintName.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }
}
