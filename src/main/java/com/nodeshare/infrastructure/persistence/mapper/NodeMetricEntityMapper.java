package com.nodeshare.infrastructure.persistence.mapper;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.NodeMetric;
import com.nodeshare.infrastructure.persistence.entity.NodeEntity;
import com.nodeshare.infrastructure.persistence.entity.NodeMetricEntity;
import org.springframework.stereotype.Component;

/**
 * Maps between pure {@link NodeMetric} domain samples and {@link NodeMetricEntity} JPA records.
 */
@Component
public final class NodeMetricEntityMapper {

    public NodeMetricEntityMapper() {
    }

    public NodeMetricEntity toEntity(NodeMetric metric, NodeEntity nodeReference) {
        if (metric == null || nodeReference == null) {
            throw new DomainValidationException("NodeMetric and node reference must not be null");
        }
        NodeMetricEntity entity = new NodeMetricEntity();
        entity.setId(metric.id());
        copyToEntity(metric, nodeReference, entity);
        return entity;
    }

    public void copyToEntity(NodeMetric metric, NodeEntity nodeReference, NodeMetricEntity target) {
        if (metric == null || nodeReference == null || target == null) {
            throw new DomainValidationException("NodeMetric, node reference, and target entity must not be null");
        }
        target.setNode(nodeReference);
        target.setRecordedAt(metric.recordedAt());
        target.setStatus(metric.status());
        target.setCpuLoad(metric.cpuLoad());
        target.setRamUsed(metric.ramUsedMb());
    }

    public NodeMetric toDomain(NodeMetricEntity entity) {
        if (entity == null || entity.getNode() == null) {
            throw new DomainValidationException("NodeMetricEntity and its node must not be null");
        }
        return NodeMetric.reconstitute(
                entity.getId(),
                entity.getNode().getId(),
                entity.getRecordedAt(),
                entity.getStatus(),
                entity.getCpuLoad(),
                entity.getRamUsed());
    }
}
