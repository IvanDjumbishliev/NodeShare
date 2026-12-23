package com.nodeshare.application.service;

import com.nodeshare.domain.allocation.AllocationRequest;
import com.nodeshare.domain.allocation.AllocationStrategyType;
import com.nodeshare.domain.exception.DomainValidationException;

public record RentalRequest(
        Long offerId, AllocationStrategyType strategy, AllocationRequest allocation, int durationMinutes) {

    public RentalRequest {
        if ((offerId == null) == (strategy == null)) {
            throw new DomainValidationException("Choose either an offer or an allocation strategy");
        }
        if (offerId != null && offerId <= 0) {
            throw new DomainValidationException("Offer id must be positive");
        }
        if (allocation == null) {
            throw new DomainValidationException("Allocation details are required");
        }
        allocation.serviceType().validateResources(allocation.requestedResources());
        if (durationMinutes <= 0) {
            throw new DomainValidationException("Rental duration must be positive");
        }
    }
}
