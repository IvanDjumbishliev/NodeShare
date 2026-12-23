package com.nodeshare.infrastructure.persistence.repository;

import com.nodeshare.domain.model.ResourceVector;

/**
 * Projection row returned when aggregating active rental resource allocations per node.
 *
 * @param nodeId the hosting node identifier
 * @param cpu summed CPU units
 * @param ramMb summed RAM in megabytes
 * @param diskGb summed disk space in gigabytes
 */
public record NodeAllocationSumRow(Long nodeId, Long cpu, Long ramMb, Long diskGb) {

    /**
     * Converts the aggregated row values into a domain {@link ResourceVector}.
     *
     * @return the summed resource vector
     */
    public ResourceVector toResourceVector() {
        return new ResourceVector(
                Math.toIntExact(cpu == null ? 0L : cpu),
                Math.toIntExact(ramMb == null ? 0L : ramMb),
                Math.toIntExact(diskGb == null ? 0L : diskGb));
    }
}
