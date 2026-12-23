package com.nodeshare.presentation.dto;

import com.nodeshare.domain.model.NodeStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record RegisterNodeRequest(
        @NotNull @PositiveOrZero Integer cpuUnits,
        @NotNull @PositiveOrZero Integer ramMb,
        @NotNull @PositiveOrZero Integer diskGb,
        NodeStatus status) {
}
