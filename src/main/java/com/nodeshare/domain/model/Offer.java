package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A provider's published offer: a service type on a node, sold at an hourly rate up to a maximum resource size.
 */
public final class Offer {

    /** Number of decimal places of an hourly rate. */
    public static final int RATE_SCALE = 4;

    /** Largest hourly rate that fits a {@code NUMERIC(12,4)} column. */
    public static final BigDecimal MAX_HOURLY_RATE = new BigDecimal("99999999.9999");

    private final Long id;

    private final Long nodeId;

    private final ServiceType serviceType;

    private BigDecimal hourlyRate;

    private ResourceVector maxResources;

    private boolean enabled;

    private Offer(
            Long id,
            Long nodeId,
            ServiceType serviceType,
            BigDecimal hourlyRate,
            ResourceVector maxResources,
            boolean enabled) {
        if (nodeId == null || nodeId <= 0) {
            throw new DomainValidationException("Offer node id must be positive");
        }
        if (serviceType == null) {
            throw new DomainValidationException("Offer service type must not be null");
        }
        if (maxResources == null) {
            throw new DomainValidationException("Offer max resources must not be null");
        }
        this.id = id;
        this.nodeId = nodeId;
        this.serviceType = serviceType;
        this.hourlyRate = normalizeHourlyRate(hourlyRate, "Hourly rate");
        this.maxResources = maxResources;
        this.enabled = enabled;
    }

    /**
     * Publishes a new, enabled offer.
     *
     * @param nodeId the identifier of the node hosting the offer
     * @param serviceType the kind of service offered
     * @param hourlyRate the price per hour
     * @param maxResources the largest resource size a customer may request
     * @return the new, not yet persisted offer
     * @throws DomainValidationException if any value is invalid or the resources do not suit the service type
     */
    public static Offer publish(
            Long nodeId,
            ServiceType serviceType,
            BigDecimal hourlyRate,
            ResourceVector maxResources) {
        Offer offer = new Offer(null, nodeId, serviceType, hourlyRate, maxResources, true);
        serviceType.validateResources(maxResources);
        return offer;
    }

    /**
     * Rebuilds a persisted offer.
     *
     * @param id the persistent identifier, must be positive
     * @param nodeId the identifier of the node hosting the offer
     * @param serviceType the kind of service offered
     * @param hourlyRate the price per hour
     * @param maxResources the largest resource size a customer may request
     * @param enabled whether the offer is currently open for rental
     * @return the reconstituted offer
     * @throws DomainValidationException if the identifier is not positive or any value is invalid
     */
    public static Offer reconstitute(
            Long id,
            Long nodeId,
            ServiceType serviceType,
            BigDecimal hourlyRate,
            ResourceVector maxResources,
            boolean enabled) {
        if (id == null || id <= 0) {
            throw new DomainValidationException("Offer id must be positive");
        }
        return new Offer(id, nodeId, serviceType, hourlyRate, maxResources, enabled);
    }

    /**
     * Validates an hourly rate and normalizes it to {@link #RATE_SCALE} decimal places.
     *
     * @param rate the rate to validate
     * @param fieldName the name of the validated field, used in the error message
     * @return the rate scaled to {@link #RATE_SCALE}
     * @throws DomainValidationException if the rate is {@code null}, negative, above {@link #MAX_HOURLY_RATE} or has
     *         more than {@link #RATE_SCALE} significant decimal places
     */
    static BigDecimal normalizeHourlyRate(BigDecimal rate, String fieldName) {
        if (rate == null) {
            throw new DomainValidationException(fieldName + " must not be null");
        }
        if (rate.signum() < 0 || rate.compareTo(MAX_HOURLY_RATE) > 0) {
            throw new DomainValidationException(fieldName + " must be between 0 and " + MAX_HOURLY_RATE);
        }
        try {
            return rate.setScale(RATE_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException scaleViolation) {
            throw new DomainValidationException(
                    fieldName + " must have at most " + RATE_SCALE + " decimal places", scaleViolation);
        }
    }

    /**
     * Tells whether this offer accepts a rental request of the given size.
     *
     * @param requested the requested resources
     * @return {@code true} if the offer is enabled, the resources suit the service type and fit the maximum
     * @throws DomainValidationException if the request is {@code null}
     */
    public boolean acceptsRequest(ResourceVector requested) {
        if (requested == null) {
            throw new DomainValidationException("Requested resources must not be null");
        }
        return enabled && serviceType.supportsResources(requested) && requested.fitsWithin(maxResources);
    }

    /**
     * Tells whether the maximum resources of this offer fit within a node's capacity.
     *
     * @param nodeCapacity the total capacity of the hosting node
     * @return {@code true} if the maximum resources fit
     */
    public boolean fitsWithinNodeCapacity(ResourceVector nodeCapacity) {
        return maxResources.fitsWithin(nodeCapacity);
    }

    /**
     * Changes the hourly rate.
     *
     * @param newHourlyRate the new price per hour
     * @throws DomainValidationException if the rate is invalid
     */
    public void updateHourlyRate(BigDecimal newHourlyRate) {
        hourlyRate = normalizeHourlyRate(newHourlyRate, "Hourly rate");
    }

    /**
     * Changes the maximum resources of the offer.
     *
     * @param newMaxResources the new maximum resources
     * @throws DomainValidationException if the resources are {@code null} or do not suit the service type
     */
    public void updateMaxResources(ResourceVector newMaxResources) {
        serviceType.validateResources(newMaxResources);
        maxResources = newMaxResources;
    }

    /**
     * Enables or disables the offer.
     *
     * @param enabled {@code true} to open the offer for rental
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** Opens the offer for rental. */
    public void enable() {
        setEnabled(true);
    }

    /** Closes the offer for rental. */
    public void disable() {
        setEnabled(false);
    }

    /**
     * Returns the persistent identifier.
     *
     * @return the identifier, or {@code null} if the offer is not persisted yet
     */
    public Long id() {
        return id;
    }

    /**
     * Returns the identifier of the hosting node.
     *
     * @return the node identifier
     */
    public Long nodeId() {
        return nodeId;
    }

    /**
     * Returns the service type.
     *
     * @return the service type
     */
    public ServiceType serviceType() {
        return serviceType;
    }

    /**
     * Returns the hourly rate.
     *
     * @return the rate with {@link #RATE_SCALE} decimal places
     */
    public BigDecimal hourlyRate() {
        return hourlyRate;
    }

    /**
     * Returns the maximum resources a customer may request.
     *
     * @return the maximum resources
     */
    public ResourceVector maxResources() {
        return maxResources;
    }

    /**
     * Tells whether the offer is open for rental.
     *
     * @return {@code true} if the offer is enabled
     */
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String toString() {
        return "Offer[id=" + id + ", nodeId=" + nodeId + ", serviceType=" + serviceType
                + ", hourlyRate=" + hourlyRate + ", maxResources=" + maxResources + ", enabled=" + enabled + "]";
    }
}
