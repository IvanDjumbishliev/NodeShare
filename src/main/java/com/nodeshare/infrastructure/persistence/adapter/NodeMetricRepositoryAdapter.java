package com.nodeshare.infrastructure.persistence.adapter;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.NodeMetric;
import com.nodeshare.domain.repository.NodeMetricRepository;
import com.nodeshare.infrastructure.persistence.entity.NodeEntity;
import com.nodeshare.infrastructure.persistence.entity.NodeMetricEntity;
import com.nodeshare.infrastructure.persistence.mapper.NodeMetricEntityMapper;
import com.nodeshare.infrastructure.persistence.repository.JpaNodeMetricRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * JPA-backed adapter implementing the {@link NodeMetricRepository} domain port.
 */
@Repository
@Transactional(readOnly = true)
public class NodeMetricRepositoryAdapter implements NodeMetricRepository {

    private final JpaNodeMetricRepository jpaNodeMetricRepository;
    private final NodeMetricEntityMapper mapper;
    private final EntityManager entityManager;

    public NodeMetricRepositoryAdapter(
            JpaNodeMetricRepository jpaNodeMetricRepository,
            NodeMetricEntityMapper mapper,
            EntityManager entityManager) {
        this.jpaNodeMetricRepository = jpaNodeMetricRepository;
        this.mapper = mapper;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public NodeMetric save(NodeMetric metric) {
        if (metric == null) {
            throw new DomainValidationException("NodeMetric must not be null");
        }
        NodeEntity nodeRef = entityManager.getReference(NodeEntity.class, metric.nodeId());
        NodeMetricEntity saved = jpaNodeMetricRepository.saveAndFlush(mapper.toEntity(metric, nodeRef));
        return mapper.toDomain(saved);
    }

    @Override
    public List<NodeMetric> findRecentByNodeId(Long nodeId, int limit) {
        if (limit <= 0) {
            throw new DomainValidationException("Metric query limit must be positive");
        }
        if (nodeId == null) {
            return List.of();
        }
        return jpaNodeMetricRepository
                .findByNodeIdOrderByRecordedAtDescIdDesc(nodeId, PageRequest.of(0, limit))
                .stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public Optional<NodeMetric> findLatestByNodeId(Long nodeId) {
        if (nodeId == null) {
            return Optional.empty();
        }
        return jpaNodeMetricRepository
                .findFirstByNodeIdOrderByRecordedAtDescIdDesc(nodeId)
                .map(mapper::toDomain);
    }
}
