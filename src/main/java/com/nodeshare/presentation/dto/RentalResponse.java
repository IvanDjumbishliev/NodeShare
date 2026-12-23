package com.nodeshare.presentation.dto;

import com.nodeshare.domain.model.InstanceRef;
import com.nodeshare.domain.model.Rental;
import com.nodeshare.domain.model.RentalStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record RentalResponse(
        Long id,
        Long offerId,
        int cpu,
        int ramMb,
        int diskGb,
        RentalStatus status,
        BigDecimal agreedRate,
        BigDecimal charge,
        Instant startsAt,
        Instant expiresAt,
        String instanceRef,
        Instant releasedAt) {

    public static RentalResponse from(Rental rental) {
        return new RentalResponse(rental.id(), rental.offerId(), rental.allocatedResources().cpu(),
                rental.allocatedResources().ramMb(), rental.allocatedResources().diskGb(), rental.status(),
                rental.agreedRate(), rental.charge(), rental.startsAt(), rental.expiresAt(),
                rental.instanceRef().map(InstanceRef::value).orElse(null), rental.releasedAt().orElse(null));
    }
}
