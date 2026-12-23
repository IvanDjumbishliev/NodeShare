package com.nodeshare.presentation.dto;

import com.nodeshare.domain.model.NodeStatus;
import jakarta.validation.constraints.PositiveOrZero;

public record UpdateNodeRequest(
        @PositiveOrZero Integer cpuUnits,
        @PositiveOrZero Integer ramMb,
        @PositiveOrZero Integer diskGb,
        NodeStatus status) {
}
