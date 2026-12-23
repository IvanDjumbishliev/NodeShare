package com.nodeshare.presentation.dto;

import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

public record UpdateOfferRequest(
        @PositiveOrZero BigDecimal hourlyRate,
        @PositiveOrZero Integer maxCpu,
        @PositiveOrZero Integer maxRamMb,
        @PositiveOrZero Integer maxDiskGb,
        Boolean enabled) {
}
