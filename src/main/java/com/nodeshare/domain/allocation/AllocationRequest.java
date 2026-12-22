package com.nodeshare.domain.allocation;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.ServiceType;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * What a customer asks the allocation to find: a service type, a resource size and an optional price ceiling.
 *
 * @param serviceType the kind of service wanted
 * @param requestedResources the resource size wanted, with at least one positive component
 * @param maxHourlyRate the highest acceptable hourly rate, or {@code null} for no price limit
 */
public record AllocationRequest(ServiceType serviceType, ResourceVector requestedResources, BigDecimal maxHourlyRate) {

    /**
     * Validates the request.
     *
     * @throws DomainValidationException if the service type or resources are missing, the resources have no positive
     *         component, or a given rate is negative, above {@link Offer#MAX_HOURLY_RATE} or more precise than
     *         {@link Offer#RATE_SCALE} decimal places
     */
    public AllocationRequest {
        if (serviceType == null) {
            throw new DomainValidationException("Allocation request service type must not be null");
        }
        if (requestedResources == null || !requestedResources.hasPositiveComponent()) {
            throw new DomainValidationException("Allocation request resources must have a positive component");
        }
        if (maxHourlyRate != null) {
            maxHourlyRate = validateMaxHourlyRate(maxHourlyRate);
        }
    }

    private static BigDecimal validateMaxHourlyRate(BigDecimal rate) {
        if (rate.signum() < 0 || rate.compareTo(Offer.MAX_HOURLY_RATE) > 0) {
            throw new DomainValidationException(
                    "Allocation request max hourly rate must be between 0 and " + Offer.MAX_HOURLY_RATE);
        }
        try {
            return rate.setScale(Offer.RATE_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException scaleViolation) {
            throw new DomainValidationException(
                    "Allocation request max hourly rate must have at most " + Offer.RATE_SCALE + " decimal places",
                    scaleViolation);
        }
    }
}
