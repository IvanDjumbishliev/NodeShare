package com.nodeshare.infrastructure.persistence.adapter;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.NodeStatus;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.ServiceType;
import com.nodeshare.domain.repository.OfferRepository;
import com.nodeshare.infrastructure.persistence.entity.NodeEntity;
import com.nodeshare.infrastructure.persistence.entity.OfferEntity;
import com.nodeshare.infrastructure.persistence.mapper.OfferEntityMapper;
import com.nodeshare.infrastructure.persistence.repository.JpaOfferRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * JPA-backed adapter implementing the {@link OfferRepository} domain port.
 */
@Repository
@Transactional(readOnly = true)
public class OfferRepositoryAdapter implements OfferRepository {

    private final JpaOfferRepository jpaOfferRepository;
    private final OfferEntityMapper mapper;
    private final EntityManager entityManager;

    public OfferRepositoryAdapter(
            JpaOfferRepository jpaOfferRepository,
            OfferEntityMapper mapper,
            EntityManager entityManager) {
        this.jpaOfferRepository = jpaOfferRepository;
        this.mapper = mapper;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Offer save(Offer offer) {
        if (offer == null) {
            throw new DomainValidationException("Offer must not be null");
        }
        NodeEntity nodeRef = entityManager.getReference(NodeEntity.class, offer.nodeId());
        OfferEntity saved = jpaOfferRepository.saveAndFlush(mapper.toEntity(offer, nodeRef));
        return mapper.toDomain(saved);
    }

    @Override
    public Optional<Offer> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return jpaOfferRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<Long> findNodeIdByOfferId(Long offerId) {
        if (offerId == null) {
            return Optional.empty();
        }
        return jpaOfferRepository.findNodeIdByOfferId(offerId);
    }

    @Override
    public List<Offer> findByNodeId(Long nodeId) {
        if (nodeId == null) {
            return List.of();
        }
        return jpaOfferRepository.findByNodeIdOrderByIdAsc(nodeId).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public List<Offer> findByOwnerId(Long ownerId) {
        if (ownerId == null) {
            return List.of();
        }
        return jpaOfferRepository.findByOwnerIdOrderByIdAsc(ownerId).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public List<Offer> findAvailableOffers(
            ServiceType serviceType,
            ResourceVector minResources,
            BigDecimal maxHourlyRate) {
        if (maxHourlyRate != null && maxHourlyRate.signum() < 0) {
            return List.of();
        }
        ResourceVector effectiveMin = minResources != null ? minResources : ResourceVector.ZERO;
        BigDecimal effectiveMaxRate = maxHourlyRate == null || maxHourlyRate.compareTo(Offer.MAX_HOURLY_RATE) > 0
                ? Offer.MAX_HOURLY_RATE
                : maxHourlyRate;

        List<OfferEntity> entities = serviceType == null
                ? jpaOfferRepository.findAvailableOffersAllTypes(
                        NodeStatus.ONLINE,
                        effectiveMin.cpu(),
                        effectiveMin.ramMb(),
                        effectiveMin.diskGb(),
                        effectiveMaxRate)
                : jpaOfferRepository.findAvailableOffersByServiceType(
                        NodeStatus.ONLINE,
                        serviceType,
                        effectiveMin.cpu(),
                        effectiveMin.ramMb(),
                        effectiveMin.diskGb(),
                        effectiveMaxRate);
        return entities.stream().map(mapper::toDomain).toList();
    }
}
