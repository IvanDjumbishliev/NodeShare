package com.nodeshare.infrastructure.persistence.adapter;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.StaleResourceException;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.repository.NodeRepository;
import com.nodeshare.infrastructure.persistence.entity.NodeEntity;
import com.nodeshare.infrastructure.persistence.entity.UserEntity;
import com.nodeshare.infrastructure.persistence.mapper.NodeEntityMapper;
import com.nodeshare.infrastructure.persistence.repository.JpaNodeRepository;
import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * JPA-backed adapter implementing the {@link NodeRepository} domain port.
 */
@Repository
@Transactional(readOnly = true)
public class NodeRepositoryAdapter implements NodeRepository {

    private final JpaNodeRepository jpaNodeRepository;
    private final NodeEntityMapper mapper;
    private final EntityManager entityManager;

    public NodeRepositoryAdapter(
            JpaNodeRepository jpaNodeRepository,
            NodeEntityMapper mapper,
            EntityManager entityManager) {
        this.jpaNodeRepository = jpaNodeRepository;
        this.mapper = mapper;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Node save(Node node) {
        if (node == null) {
            throw new DomainValidationException("Node must not be null");
        }
        UserEntity ownerRef = entityManager.getReference(UserEntity.class, node.ownerId());
        try {
            NodeEntity saved = jpaNodeRepository.saveAndFlush(mapper.toEntity(node, ownerRef));
            return mapper.toDomain(saved);
        } catch (OptimisticLockingFailureException failure) {
            throw new StaleResourceException("Node changed or was removed before the update", failure);
        }
    }

    @Override
    public Optional<Node> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return jpaNodeRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Node> findByIdForUpdate(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return PersistenceSupport.findFreshForUpdate(entityManager, NodeEntity.class, id).map(mapper::toDomain);
    }

    @Override
    public List<Node> findByOwnerId(Long ownerId) {
        if (ownerId == null) {
            return List.of();
        }
        return jpaNodeRepository.findByOwnerIdOrderByIdAsc(ownerId).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public List<Node> findAllByIdIn(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return jpaNodeRepository.findByIdInOrderByIdAsc(ids).stream()
                .map(mapper::toDomain)
                .toList();
    }
}
