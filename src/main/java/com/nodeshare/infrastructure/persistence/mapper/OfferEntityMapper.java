package com.nodeshare.infrastructure.persistence.mapper;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.infrastructure.persistence.entity.NodeEntity;
import com.nodeshare.infrastructure.persistence.entity.OfferEntity;
import org.springframework.stereotype.Component;

/**
 * Maps between pure {@link Offer} domain aggregates and {@link OfferEntity} JPA records.
 */
@Component
public final class OfferEntityMapper {

    public OfferEntityMapper() {
    }

    public OfferEntity toEntity(Offer offer, NodeEntity nodeReference) {
        if (offer == null || nodeReference == null) {
            throw new DomainValidationException("Offer and node reference must not be null");
        }
        OfferEntity entity = new OfferEntity();
        entity.setId(offer.id());
        copyToEntity(offer, nodeReference, entity);
        return entity;
    }

    public void copyToEntity(Offer offer, NodeEntity nodeReference, OfferEntity target) {
        if (offer == null || nodeReference == null || target == null) {
            throw new DomainValidationException("Offer, node reference, and target entity must not be null");
        }
        target.setNode(nodeReference);
        target.setServiceType(offer.serviceType());
        target.setHourlyRate(offer.hourlyRate());
        target.setMaxCpu(offer.maxResources().cpu());
        target.setMaxRam(offer.maxResources().ramMb());
        target.setMaxDisk(offer.maxResources().diskGb());
        target.setEnabled(offer.isEnabled());
    }

    public Offer toDomain(OfferEntity entity) {
        if (entity == null || entity.getNode() == null) {
            throw new DomainValidationException("OfferEntity and its node must not be null");
        }
        ResourceVector maxResources = new ResourceVector(
                entity.getMaxCpu(),
                entity.getMaxRam(),
                entity.getMaxDisk());
        return Offer.reconstitute(
                entity.getId(),
                entity.getNode().getId(),
                entity.getServiceType(),
                entity.getHourlyRate(),
                maxResources,
                entity.isEnabled());
    }
}
