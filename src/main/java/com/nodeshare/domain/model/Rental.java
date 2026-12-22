package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.InvalidRentalStateException;
import com.nodeshare.domain.exception.UnauthorizedOperationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/**
 * A customer's time-boxed claim on resources of an offer, with an upfront charge and a release lifecycle.
 */
public final class Rental {

    private final Long id;

    private final Long customerId;

    private final Long offerId;

    private final ResourceVector allocatedResources;

    private RentalStatus status;

    private final BigDecimal agreedRate;

    private final BigDecimal charge;

    private final Instant startsAt;

    private final Instant expiresAt;

    private InstanceRef instanceRef;

    private Instant releasedAt;

    private Rental(
            Long id,
            Long customerId,
            Long offerId,
            ResourceVector allocatedResources,
            RentalStatus status,
            BigDecimal agreedRate,
            BigDecimal charge,
            Instant startsAt,
            Instant expiresAt,
            InstanceRef instanceRef,
            Instant releasedAt) {
        requirePositiveId(customerId, "Rental customer id");
        requirePositiveId(offerId, "Rental offer id");
        if (allocatedResources == null || !allocatedResources.hasPositiveComponent()) {
            throw new DomainValidationException("Rental allocated resources must have a positive component");
        }
        if (startsAt == null || expiresAt == null || !expiresAt.isAfter(startsAt)) {
            throw new DomainValidationException("Rental expiry must be after its start");
        }
        this.id = id;
        this.customerId = customerId;
        this.offerId = offerId;
        this.allocatedResources = allocatedResources;
        this.status = status;
        this.agreedRate = Offer.normalizeHourlyRate(agreedRate, "Agreed rate");
        this.charge = User.normalizeBalance(charge, "Rental charge");
        this.startsAt = startsAt;
        this.expiresAt = expiresAt;
        this.instanceRef = instanceRef;
        this.releasedAt = releasedAt;
    }

    /**
     * Activates a new rental that starts as {@link RentalStatus#ACTIVE}.
     *
     * @param customerId the identifier of the renting customer
     * @param offerId the identifier of the rented offer
     * @param allocatedResources the resources reserved for the rental
     * @param agreedRate the hourly rate agreed at rental time
     * @param charge the total amount charged upfront
     * @param startsAt the start time
     * @param expiresAt the expiry time, after the start time
     * @return the new, not yet persisted rental
     * @throws DomainValidationException if any value is invalid
     */
    public static Rental activate(
            Long customerId,
            Long offerId,
            ResourceVector allocatedResources,
            BigDecimal agreedRate,
            BigDecimal charge,
            Instant startsAt,
            Instant expiresAt) {
        return new Rental(
                null,
                customerId,
                offerId,
                allocatedResources,
                RentalStatus.ACTIVE,
                agreedRate,
                charge,
                startsAt,
                expiresAt,
                null,
                null);
    }

    /**
     * Rebuilds a persisted rental.
     *
     * @param id the persistent identifier, must be positive
     * @param customerId the identifier of the renting customer
     * @param offerId the identifier of the rented offer
     * @param allocatedResources the resources reserved for the rental
     * @param status the current lifecycle status
     * @param agreedRate the hourly rate agreed at rental time
     * @param charge the total amount charged upfront
     * @param startsAt the start time
     * @param expiresAt the expiry time
     * @param instanceRef the backing instance reference, may be {@code null}
     * @param releasedAt the release time, present exactly when the rental is not active
     * @return the reconstituted rental
     * @throws DomainValidationException if any value is invalid or the status and release time are inconsistent
     */
    public static Rental reconstitute(
            Long id,
            Long customerId,
            Long offerId,
            ResourceVector allocatedResources,
            RentalStatus status,
            BigDecimal agreedRate,
            BigDecimal charge,
            Instant startsAt,
            Instant expiresAt,
            InstanceRef instanceRef,
            Instant releasedAt) {
        requirePositiveId(id, "Rental id");
        if (status == null) {
            throw new DomainValidationException("Rental status must not be null");
        }
        if ((status == RentalStatus.ACTIVE) != (releasedAt == null)) {
            throw new DomainValidationException("Rental release time must be present exactly when it is not active");
        }
        return new Rental(
                id,
                customerId,
                offerId,
                allocatedResources,
                status,
                agreedRate,
                charge,
                startsAt,
                expiresAt,
                instanceRef,
                releasedAt);
    }

    private static void requirePositiveId(Long identifier, String fieldName) {
        if (identifier == null || identifier <= 0) {
            throw new DomainValidationException(fieldName + " must be positive");
        }
    }

    /**
     * Tells whether the given user is the customer of this rental.
     *
     * @param userId the user identifier to check
     * @return {@code true} if the user is the customer
     */
    public boolean isOwnedBy(Long userId) {
        return customerId.equals(userId);
    }

    /**
     * Ensures that the given user is the customer of this rental.
     *
     * @param userId the user identifier to check
     * @throws DomainValidationException if the identifier is {@code null}
     * @throws UnauthorizedOperationException if the user is not the customer
     */
    public void requireOwnedBy(Long userId) {
        if (userId == null) {
            throw new DomainValidationException("User id must not be null");
        }
        if (!isOwnedBy(userId)) {
            throw new UnauthorizedOperationException("User " + userId + " does not own rental " + id);
        }
    }

    /**
     * Tells whether the rental is still active.
     *
     * @return {@code true} if the status is {@link RentalStatus#ACTIVE}
     */
    public boolean isActive() {
        return status == RentalStatus.ACTIVE;
    }

    /**
     * Records the runtime instance backing this rental; it can be assigned only once.
     *
     * @param newInstanceRef the instance reference
     * @throws DomainValidationException if the reference is {@code null}
     * @throws InvalidRentalStateException if the rental is not active or already has an instance reference
     */
    public void assignInstanceRef(InstanceRef newInstanceRef) {
        if (newInstanceRef == null) {
            throw new DomainValidationException("Instance reference must not be null");
        }
        if (status != RentalStatus.ACTIVE) {
            throw new InvalidRentalStateException("Instance can only be assigned to an active rental");
        }
        if (instanceRef != null) {
            throw new InvalidRentalStateException("Rental already has an instance reference");
        }
        instanceRef = newInstanceRef;
    }

    /**
     * Terminates the rental early.
     *
     * @param now the termination time
     * @return {@code true} if the rental was terminated, {@code false} if it was already released
     * @throws DomainValidationException if the time is {@code null} or before the rental start
     */
    public boolean terminate(Instant now) {
        if (now == null) {
            throw new DomainValidationException("Termination time must not be null");
        }
        if (status == RentalStatus.TERMINATED || status == RentalStatus.EXPIRED) {
            return false;
        }
        if (now.isBefore(startsAt)) {
            throw new DomainValidationException("Rental cannot be terminated before it starts");
        }
        status = RentalStatus.TERMINATED;
        releasedAt = now;
        return true;
    }

    /**
     * Expires the rental once its end time has been reached.
     *
     * @param now the expiry processing time
     * @return {@code true} if the rental was expired, {@code false} if it was already released
     * @throws DomainValidationException if the time is {@code null}
     * @throws InvalidRentalStateException if the rental has not reached its expiry time yet
     */
    public boolean expire(Instant now) {
        if (now == null) {
            throw new DomainValidationException("Expiry time must not be null");
        }
        if (status == RentalStatus.EXPIRED || status == RentalStatus.TERMINATED) {
            return false;
        }
        if (now.isBefore(expiresAt)) {
            throw new InvalidRentalStateException("Rental has not reached its expiry time");
        }
        status = RentalStatus.EXPIRED;
        releasedAt = now;
        return true;
    }

    /**
     * Returns the persistent identifier.
     *
     * @return the identifier, or {@code null} if the rental is not persisted yet
     */
    public Long id() {
        return id;
    }

    /**
     * Returns the customer identifier.
     *
     * @return the identifier of the renting customer
     */
    public Long customerId() {
        return customerId;
    }

    /**
     * Returns the offer identifier.
     *
     * @return the identifier of the rented offer
     */
    public Long offerId() {
        return offerId;
    }

    /**
     * Returns the reserved resources.
     *
     * @return the allocated resources
     */
    public ResourceVector allocatedResources() {
        return allocatedResources;
    }

    /**
     * Returns the lifecycle status.
     *
     * @return the status
     */
    public RentalStatus status() {
        return status;
    }

    /**
     * Returns the agreed hourly rate.
     *
     * @return the rate with {@link Offer#RATE_SCALE} decimal places
     */
    public BigDecimal agreedRate() {
        return agreedRate;
    }

    /**
     * Returns the upfront charge.
     *
     * @return the charge with {@link User#BALANCE_SCALE} decimal places
     */
    public BigDecimal charge() {
        return charge;
    }

    /**
     * Returns the start time.
     *
     * @return the start time
     */
    public Instant startsAt() {
        return startsAt;
    }

    /**
     * Returns the expiry time.
     *
     * @return the expiry time
     */
    public Instant expiresAt() {
        return expiresAt;
    }

    /**
     * Returns the backing instance reference, if one was assigned.
     *
     * @return the instance reference or empty
     */
    public Optional<InstanceRef> instanceRef() {
        return Optional.ofNullable(instanceRef);
    }

    /**
     * Returns the release time, if the rental has been released.
     *
     * @return the release time or empty
     */
    public Optional<Instant> releasedAt() {
        return Optional.ofNullable(releasedAt);
    }

    @Override
    public String toString() {
        return "Rental[id=" + id + ", customerId=" + customerId + ", offerId=" + offerId
                + ", allocatedResources=" + allocatedResources + ", status=" + status
                + ", startsAt=" + startsAt + ", expiresAt=" + expiresAt + "]";
    }
}
