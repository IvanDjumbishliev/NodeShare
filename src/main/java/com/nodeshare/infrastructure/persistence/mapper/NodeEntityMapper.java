package com.nodeshare.infrastructure.persistence.mapper;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.infrastructure.persistence.entity.NodeEntity;
import com.nodeshare.infrastructure.persistence.entity.UserEntity;
import org.springframework.stereotype.Component;

/**
 * Maps between pure {@link Node} domain aggregates and {@link NodeEntity} JPA records.
 */
@Component
public final class NodeEntityMapper {

    public NodeEntityMapper() {
    }

    public NodeEntity toEntity(Node node, UserEntity ownerReference) {
        if (node == null || ownerReference == null) {
            throw new DomainValidationException("Node and owner reference must not be null");
        }
        NodeEntity entity = new NodeEntity();
        entity.setId(node.id());
        entity.setVersion(node.version());
        copyToEntity(node, ownerReference, entity);
        return entity;
    }

    public void copyToEntity(Node node, UserEntity ownerReference, NodeEntity target) {
        if (node == null || ownerReference == null || target == null) {
            throw new DomainValidationException("Node, owner reference, and target entity must not be null");
        }
        target.setOwner(ownerReference);
        target.setCpuUnits(node.capacity().cpu());
        target.setRamMb(node.capacity().ramMb());
        target.setDiskGb(node.capacity().diskGb());
        target.setStatus(node.status());
    }

    public Node toDomain(NodeEntity entity) {
        if (entity == null || entity.getOwner() == null) {
            throw new DomainValidationException("NodeEntity and its owner must not be null");
        }
        ResourceVector capacity = new ResourceVector(
                entity.getCpuUnits(),
                entity.getRamMb(),
                entity.getDiskGb());
        return Node.reconstitute(
                entity.getId(),
                entity.getOwner().getId(),
                capacity,
                entity.getStatus(),
                entity.getVersion());
    }
}
