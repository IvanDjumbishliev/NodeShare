package com.nodeshare.infrastructure.persistence.repository;

import com.nodeshare.infrastructure.persistence.entity.NodeEntity;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link NodeEntity} records.
 */
public interface JpaNodeRepository extends JpaRepository<NodeEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT n FROM NodeEntity n WHERE n.id = :id")
    Optional<NodeEntity> findByIdForUpdate(@Param("id") Long id);

    List<NodeEntity> findByOwnerIdOrderByIdAsc(Long ownerId);

    List<NodeEntity> findByIdInOrderByIdAsc(Collection<Long> ids);
}
