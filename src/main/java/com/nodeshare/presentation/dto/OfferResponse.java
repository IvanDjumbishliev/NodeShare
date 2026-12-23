package com.nodeshare.presentation.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nodeshare.application.service.MarketplaceService;
import com.nodeshare.domain.allocation.OfferCandidate;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.ServiceType;
import java.math.BigDecimal;

public record OfferResponse(
        Long id,
        Long nodeId,
        ServiceType serviceType,
        BigDecimal hourlyRate,
        boolean enabled,
        ResourceVector maxResources,
        @JsonInclude(JsonInclude.Include.NON_NULL) ResourceVector availableResources) {

    public static OfferResponse from(Offer offer, ResourceVector available) {
        return new OfferResponse(
                offer.id(),
                offer.nodeId(),
                offer.serviceType(),
                offer.hourlyRate(),
                offer.isEnabled(),
                offer.maxResources(),
                available);
    }

    public static OfferResponse from(OfferCandidate candidate) {
        return from(candidate.offer(), MarketplaceService.rentableResources(candidate));
    }
}
