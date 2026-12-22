package com.nodeshare.domain.allocation;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.Offer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Decides which offer candidates may serve an allocation request.
 */
public final class OfferEligibilityPolicy {

    /**
     * Tells whether a candidate may serve the request.
     *
     * <p>A candidate is eligible when its node is online, its offer is enabled and of the requested service type, the
     * requested resources suit that service type and fit within both the offer maximum and the node's available
     * capacity, and the offer's hourly rate does not exceed the optional price ceiling.
     *
     * @param candidate the candidate to check
     * @param request the request to serve
     * @return {@code true} if the candidate is eligible
     * @throws DomainValidationException if the candidate or the request is {@code null}
     */
    public boolean isEligible(OfferCandidate candidate, AllocationRequest request) {
        if (candidate == null) {
            throw new DomainValidationException("Offer candidate must not be null");
        }
        if (request == null) {
            throw new DomainValidationException("Allocation request must not be null");
        }
        Offer offer = candidate.offer();
        return candidate.node().isOnline()
                && offer.isEnabled()
                && offer.serviceType() == request.serviceType()
                && request.serviceType().supportsResources(request.requestedResources())
                && request.requestedResources().fitsWithin(offer.maxResources())
                && request.requestedResources().fitsWithin(candidate.nodeAvailableCapacity())
                && isWithinPriceCeiling(offer, request);
    }

    /**
     * Keeps only the candidates that may serve the request, preserving their order.
     *
     * @param candidates the candidates to filter, left unmodified
     * @param request the request to serve
     * @return a new unmodifiable list of the eligible candidates
     * @throws DomainValidationException if the list, the request or any list element is {@code null}
     */
    public List<OfferCandidate> filterEligible(List<OfferCandidate> candidates, AllocationRequest request) {
        if (candidates == null) {
            throw new DomainValidationException("Offer candidates must not be null");
        }
        if (request == null) {
            throw new DomainValidationException("Allocation request must not be null");
        }
        List<OfferCandidate> eligibleCandidates = new ArrayList<>();
        for (OfferCandidate candidate : candidates) {
            if (isEligible(candidate, request)) {
                eligibleCandidates.add(candidate);
            }
        }
        return Collections.unmodifiableList(eligibleCandidates);
    }

    private boolean isWithinPriceCeiling(Offer offer, AllocationRequest request) {
        return request.maxHourlyRate() == null || offer.hourlyRate().compareTo(request.maxHourlyRate()) <= 0;
    }
}
