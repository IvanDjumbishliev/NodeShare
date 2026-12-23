package com.nodeshare.infrastructure.persistence.repository;

import com.nodeshare.infrastructure.persistence.entity.NodeEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link NodeEntity} records.
 */
public interface JpaNodeRepository extends JpaRepository<NodeEntity, Long> {

    List<NodeEntity> findByOwnerIdOrderByIdAsc(Long ownerId);

    List<NodeEntity> findByIdInOrderByIdAsc(Collection<Long> ids);
}
