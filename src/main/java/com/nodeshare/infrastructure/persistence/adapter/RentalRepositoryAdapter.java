package com.nodeshare.infrastructure.persistence.adapter;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.Rental;
import com.nodeshare.domain.model.RentalStatus;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.repository.RentalRepository;
import com.nodeshare.infrastructure.persistence.entity.OfferEntity;
import com.nodeshare.infrastructure.persistence.entity.RentalEntity;
import com.nodeshare.infrastructure.persistence.entity.UserEntity;
import com.nodeshare.infrastructure.persistence.mapper.RentalEntityMapper;
import com.nodeshare.infrastructure.persistence.repository.JpaRentalRepository;
import com.nodeshare.infrastructure.persistence.repository.NodeAllocationSumRow;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * JPA-backed adapter implementing the {@link RentalRepository} domain port.
 */
@Repository
@Transactional(readOnly = true)
public class RentalRepositoryAdapter implements RentalRepository {

    private final JpaRentalRepository jpaRentalRepository;
    private final RentalEntityMapper mapper;
    private final EntityManager entityManager;

    public RentalRepositoryAdapter(
            JpaRentalRepository jpaRentalRepository,
            RentalEntityMapper mapper,
            EntityManager entityManager) {
        this.jpaRentalRepository = jpaRentalRepository;
        this.mapper = mapper;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Rental save(Rental rental) {
        if (rental == null) {
            throw new DomainValidationException("Rental must not be null");
        }
        UserEntity customerRef = entityManager.getReference(UserEntity.class, rental.customerId());
        OfferEntity offerRef = entityManager.getReference(OfferEntity.class, rental.offerId());
        RentalEntity saved = jpaRentalRepository.saveAndFlush(
                mapper.toEntity(rental, customerRef, offerRef));
        return mapper.toDomain(saved);
    }

    @Override
    public Optional<Rental> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return jpaRentalRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Rental> findByIdForUpdate(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return PersistenceSupport.findFreshForUpdate(entityManager, RentalEntity.class, id).map(mapper::toDomain);
    }

    @Override
    public Optional<Long> findNodeIdByRentalId(Long rentalId) {
        if (rentalId == null) {
            return Optional.empty();
        }
        return jpaRentalRepository.findNodeIdByRentalId(rentalId);
    }

    @Override
    public List<Rental> findByCustomerId(Long customerId) {
        if (customerId == null) {
            return List.of();
        }
        return jpaRentalRepository.findByCustomerIdOrderByIdDesc(customerId).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public List<Rental> findByNodeId(Long nodeId) {
        if (nodeId == null) {
            return List.of();
        }
        return jpaRentalRepository.findByNodeIdOrderByIdDesc(nodeId).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public ResourceVector sumActiveAllocationsByNodeId(Long nodeId) {
        if (nodeId == null) {
            return ResourceVector.ZERO;
        }
        List<NodeAllocationSumRow> rows = jpaRentalRepository.sumAllocationsByNodeIdsAndStatus(
                List.of(nodeId),
                RentalStatus.ACTIVE);
        return rows.isEmpty() ? ResourceVector.ZERO : rows.getFirst().toResourceVector();
    }

    @Override
    public Map<Long, ResourceVector> sumActiveAllocationsByNodeIds(Collection<Long> nodeIds) {
        if (nodeIds == null || nodeIds.isEmpty()) {
            return Map.of();
        }
        List<NodeAllocationSumRow> rows = jpaRentalRepository.sumAllocationsByNodeIdsAndStatus(
                nodeIds,
                RentalStatus.ACTIVE);
        Map<Long, ResourceVector> allocations = new LinkedHashMap<>();
        for (NodeAllocationSumRow row : rows) {
            allocations.put(row.nodeId(), row.toResourceVector());
        }
        return Collections.unmodifiableMap(allocations);
    }

    @Override
    public List<Long> findOverdueActiveRentalIds(Instant now) {
        if (now == null) {
            throw new DomainValidationException("Reference instant must not be null");
        }
        return jpaRentalRepository.findIdsByStatusAndExpiresAtLessThanEqual(RentalStatus.ACTIVE, now);
    }
}
