package com.nodeshare.presentation.dto;

import com.nodeshare.domain.model.ServiceType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

public record PublishOfferRequest(
        @NotNull @Positive Long nodeId,
        @NotNull ServiceType serviceType,
        @NotNull @PositiveOrZero BigDecimal hourlyRate,
        @NotNull @PositiveOrZero Integer maxCpu,
        @NotNull @PositiveOrZero Integer maxRamMb,
        @NotNull @PositiveOrZero Integer maxDiskGb) {
}
