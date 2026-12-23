package com.nodeshare.infrastructure.persistence.mapper;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.InstanceRef;
import com.nodeshare.domain.model.Rental;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.infrastructure.persistence.entity.OfferEntity;
import com.nodeshare.infrastructure.persistence.entity.RentalEntity;
import com.nodeshare.infrastructure.persistence.entity.UserEntity;
import org.springframework.stereotype.Component;

/**
 * Maps between pure {@link Rental} domain aggregates and {@link RentalEntity} JPA records.
 */
@Component
public final class RentalEntityMapper {

    public RentalEntityMapper() {
    }

    public RentalEntity toEntity(Rental rental, UserEntity customerReference, OfferEntity offerReference) {
        if (rental == null || customerReference == null || offerReference == null) {
            throw new DomainValidationException("Rental, customer reference, and offer reference must not be null");
        }
        RentalEntity entity = new RentalEntity();
        entity.setId(rental.id());
        copyToEntity(rental, customerReference, offerReference, entity);
        return entity;
    }

    public void copyToEntity(
            Rental rental,
            UserEntity customerReference,
            OfferEntity offerReference,
            RentalEntity target) {
        if (rental == null || customerReference == null || offerReference == null || target == null) {
            throw new DomainValidationException("Rental, references, and target entity must not be null");
        }
        target.setCustomer(customerReference);
        target.setOffer(offerReference);
        target.setCpu(rental.allocatedResources().cpu());
        target.setRam(rental.allocatedResources().ramMb());
        target.setDisk(rental.allocatedResources().diskGb());
        target.setStatus(rental.status());
        target.setAgreedRate(rental.agreedRate());
        target.setCharge(rental.charge());
        target.setStartsAt(rental.startsAt());
        target.setExpiresAt(rental.expiresAt());
        target.setInstanceRef(rental.instanceRef().map(InstanceRef::value).orElse(null));
        target.setReleasedAt(rental.releasedAt().orElse(null));
    }

    public Rental toDomain(RentalEntity entity) {
        if (entity == null || entity.getCustomer() == null || entity.getOffer() == null) {
            throw new DomainValidationException("RentalEntity, customer, and offer must not be null");
        }
        ResourceVector allocated = new ResourceVector(
                entity.getCpu(),
                entity.getRam(),
                entity.getDisk());
        InstanceRef instanceRef = entity.getInstanceRef() != null
                ? new InstanceRef(entity.getInstanceRef())
                : null;
        return Rental.reconstitute(
                entity.getId(),
                entity.getCustomer().getId(),
                entity.getOffer().getId(),
                allocated,
                entity.getStatus(),
                entity.getAgreedRate(),
                entity.getCharge(),
                entity.getStartsAt(),
                entity.getExpiresAt(),
                instanceRef,
                entity.getReleasedAt());
    }
}
