package com.nodeshare.infrastructure.persistence.repository;

import com.nodeshare.infrastructure.persistence.entity.NodeMetricEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link NodeMetricEntity} records.
 */
public interface JpaNodeMetricRepository extends JpaRepository<NodeMetricEntity, Long> {

    List<NodeMetricEntity> findByNodeIdOrderByRecordedAtDescIdDesc(Long nodeId, Pageable pageable);

    Optional<NodeMetricEntity> findFirstByNodeIdOrderByRecordedAtDescIdDesc(Long nodeId);
}
