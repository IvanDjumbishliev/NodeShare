package com.nodeshare.presentation.dto;

import com.nodeshare.application.service.RentalRequest;
import com.nodeshare.domain.allocation.AllocationRequest;
import com.nodeshare.domain.allocation.AllocationStrategyType;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.ServiceType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

public record CreateRentalRequest(
        @Positive Long offerId,
        AllocationStrategyType strategy,
        @NotNull ServiceType serviceType,
        @PositiveOrZero int cpu,
        @PositiveOrZero int ramMb,
        @PositiveOrZero int diskGb,
        @Positive int durationMinutes,
        @PositiveOrZero BigDecimal maxHourlyRate) {

    public RentalRequest toRequest() {
        var allocation = new AllocationRequest(serviceType, new ResourceVector(cpu, ramMb, diskGb), maxHourlyRate);
        return new RentalRequest(offerId, strategy, allocation, durationMinutes);
    }
}
