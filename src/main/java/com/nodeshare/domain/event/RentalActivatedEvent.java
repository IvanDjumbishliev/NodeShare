package com.nodeshare.domain.event;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.InstanceRef;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.User;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Raised after a rental has been activated and its charge was taken.
 *
 * @param rentalId the identifier of the activated rental
 * @param nodeId the identifier of the node hosting the rental
 * @param offerId the identifier of the rented offer
 * @param customerId the identifier of the renting customer
 * @param allocatedResources the resources reserved for the rental
 * @param charge the amount charged, between zero and {@link User#MAX_BALANCE}
 * @param instanceRef the backing instance reference, may be {@code null}
 * @param occurredAt the time the rental was activated
 */
public record RentalActivatedEvent(
        Long rentalId,
        Long nodeId,
        Long offerId,
        Long customerId,
        ResourceVector allocatedResources,
        BigDecimal charge,
        InstanceRef instanceRef,
        Instant occurredAt) implements DomainEvent {

    /**
     * Creates the event, normalizing the charge to two decimal places.
     *
     * @throws DomainValidationException if an identifier is not positive, a required value is {@code null} or the
     *         charge is negative, too large or has more than two decimal places
     */
    public RentalActivatedEvent {
        requirePositiveId(rentalId, "Rental id");
        requirePositiveId(nodeId, "Node id");
        requirePositiveId(offerId, "Offer id");
        requirePositiveId(customerId, "Customer id");
        if (allocatedResources == null) {
            throw new DomainValidationException("Allocated resources must not be null");
        }
        if (occurredAt == null) {
            throw new DomainValidationException("Occurrence time must not be null");
        }
        charge = normalizeCharge(charge);
    }

    private static void requirePositiveId(Long identifier, String fieldName) {
        if (identifier == null || identifier <= 0) {
            throw new DomainValidationException(fieldName + " must be positive");
        }
    }

    private static BigDecimal normalizeCharge(BigDecimal charge) {
        if (charge == null || charge.signum() < 0 || charge.compareTo(User.MAX_BALANCE) > 0) {
            throw new DomainValidationException("Charge must be between 0 and " + User.MAX_BALANCE);
        }
        try {
            return charge.setScale(User.BALANCE_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException scaleViolation) {
            throw new DomainValidationException(
                    "Charge must have at most " + User.BALANCE_SCALE + " decimal places", scaleViolation);
        }
    }
}
