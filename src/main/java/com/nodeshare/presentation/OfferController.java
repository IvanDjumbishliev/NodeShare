package com.nodeshare.presentation;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nodeshare.application.port.AuthenticatedUser;
import com.nodeshare.application.service.MarketplaceService;
import com.nodeshare.domain.allocation.AllocationRequest;
import com.nodeshare.domain.allocation.AllocationStrategyType;
import com.nodeshare.domain.allocation.OfferCandidate;
import com.nodeshare.domain.exception.InsufficientCapacityException;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.ServiceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/offers")
public class OfferController {

    private final MarketplaceService marketplace;

    public OfferController(MarketplaceService marketplace) {
        this.marketplace = marketplace;
    }

    @PostMapping
    public ResponseEntity<OfferResponse> publish(@AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody PublishOfferRequest request) {
        ResourceVector maximum = new ResourceVector(request.maxCpu(), request.maxRamMb(), request.maxDiskGb());
        Offer offer = marketplace.publishOffer(principal.userId(), request.nodeId(), request.serviceType(),
                request.hourlyRate(), maximum);
        return ResponseEntity.status(HttpStatus.CREATED).body(OfferResponse.from(offer, null));
    }

    @PatchMapping("/{id}")
    public OfferResponse update(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable @Positive Long id,
            @Valid @RequestBody UpdateOfferRequest request) {
        Offer offer = marketplace.updateOffer(principal.userId(), id, request.hourlyRate(), request.maxCpu(),
                request.maxRamMb(), request.maxDiskGb(), request.enabled());
        return OfferResponse.from(offer, null);
    }

    @GetMapping
    public List<OfferResponse> browse(@RequestParam(required = false) ServiceType serviceType,
            @RequestParam(defaultValue = "0") int cpu, @RequestParam(defaultValue = "0") int ramMb,
            @RequestParam(defaultValue = "0") int diskGb, @RequestParam(required = false) BigDecimal maxHourlyRate) {
        return marketplace.browse(serviceType, new ResourceVector(cpu, ramMb, diskGb), maxHourlyRate).stream()
                .map(OfferResponse::from)
                .toList();
    }

    @GetMapping("/recommendation")
    public OfferResponse recommend(@RequestParam ServiceType serviceType, @RequestParam AllocationStrategyType strategy,
            @RequestParam(defaultValue = "0") int cpu, @RequestParam(defaultValue = "0") int ramMb,
            @RequestParam(defaultValue = "0") int diskGb, @RequestParam(required = false) BigDecimal maxHourlyRate) {
        AllocationRequest request = new AllocationRequest(serviceType, new ResourceVector(cpu, ramMb, diskGb),
                maxHourlyRate);
        return marketplace.recommend(request, strategy).map(OfferResponse::from)
                .orElseThrow(() -> new InsufficientCapacityException("No matching offer found"));
    }

    public record PublishOfferRequest(
            @NotNull @Positive Long nodeId,
            @NotNull ServiceType serviceType,
            @NotNull @PositiveOrZero BigDecimal hourlyRate,
            @NotNull @PositiveOrZero Integer maxCpu,
            @NotNull @PositiveOrZero Integer maxRamMb,
            @NotNull @PositiveOrZero Integer maxDiskGb) {
    }

    public record UpdateOfferRequest(
            @PositiveOrZero BigDecimal hourlyRate,
            @PositiveOrZero Integer maxCpu,
            @PositiveOrZero Integer maxRamMb,
            @PositiveOrZero Integer maxDiskGb,
            Boolean enabled) {
    }

    public record OfferResponse(Long id, Long nodeId, ServiceType serviceType, BigDecimal hourlyRate, boolean enabled,
            ResourceVector maxResources, @JsonInclude(JsonInclude.Include.NON_NULL) ResourceVector availableResources) {

        private static OfferResponse from(Offer offer, ResourceVector available) {
            return new OfferResponse(offer.id(), offer.nodeId(), offer.serviceType(), offer.hourlyRate(),
                    offer.isEnabled(), offer.maxResources(), available);
        }

        private static OfferResponse from(OfferCandidate candidate) {
            return from(candidate.offer(), MarketplaceService.rentableResources(candidate));
        }
    }
}
