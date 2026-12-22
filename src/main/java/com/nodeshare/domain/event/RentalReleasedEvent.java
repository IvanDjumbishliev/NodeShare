package com.nodeshare.domain.event;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.InstanceRef;
import com.nodeshare.domain.model.RentalStatus;
import com.nodeshare.domain.model.ResourceVector;
import java.time.Instant;

/**
 * Raised after a rental has been released, either by termination or by expiry.
 *
 * @param rentalId the identifier of the released rental
 * @param nodeId the identifier of the node hosting the rental
 * @param offerId the identifier of the rented offer
 * @param customerId the identifier of the renting customer
 * @param finalStatus the terminal status, never {@link RentalStatus#ACTIVE}
 * @param releasedResources the resources given back to the node
 * @param instanceRef the backing instance reference, may be {@code null}
 * @param occurredAt the time the rental was released
 */
public record RentalReleasedEvent(
        Long rentalId,
        Long nodeId,
        Long offerId,
        Long customerId,
        RentalStatus finalStatus,
        ResourceVector releasedResources,
        InstanceRef instanceRef,
        Instant occurredAt) implements DomainEvent {

    /**
     * Creates the event.
     *
     * @throws DomainValidationException if an identifier is not positive, a required value is {@code null} or the
     *         final status is missing or still active
     */
    public RentalReleasedEvent {
        requirePositiveId(rentalId, "Rental id");
        requirePositiveId(nodeId, "Node id");
        requirePositiveId(offerId, "Offer id");
        requirePositiveId(customerId, "Customer id");
        if (finalStatus == null || finalStatus == RentalStatus.ACTIVE) {
            throw new DomainValidationException("Final status must be a released status");
        }
        if (releasedResources == null) {
            throw new DomainValidationException("Released resources must not be null");
        }
        if (occurredAt == null) {
            throw new DomainValidationException("Occurrence time must not be null");
        }
    }

    private static void requirePositiveId(Long identifier, String fieldName) {
        if (identifier == null || identifier <= 0) {
            throw new DomainValidationException(fieldName + " must be positive");
        }
    }
}
