package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;

/**
 * Immutable vector of compute resources: CPU cores, RAM in megabytes and disk in gigabytes.
 *
 * @param cpu number of CPU cores, never negative
 * @param ramMb amount of RAM in megabytes, never negative
 * @param diskGb amount of disk space in gigabytes, never negative
 */
public record ResourceVector(int cpu, int ramMb, int diskGb) {

    /** The empty resource vector; every component is zero. */
    public static final ResourceVector ZERO = new ResourceVector(0, 0, 0);

    /**
     * Creates a resource vector.
     *
     * @throws DomainValidationException if any component is negative
     */
    public ResourceVector {
        if (cpu < 0 || ramMb < 0 || diskGb < 0) {
            throw new DomainValidationException(
                    "Resource components must not be negative: cpu=" + cpu + ", ramMb=" + ramMb + ", diskGb=" + diskGb);
        }
    }

    /**
     * Tells whether at least one component is greater than zero.
     *
     * @return {@code true} if any component is positive
     */
    public boolean hasPositiveComponent() {
        return cpu > 0 || ramMb > 0 || diskGb > 0;
    }

    /**
     * Tells whether every component of this vector is less than or equal to the matching component of the limit.
     *
     * @param limit the vector to compare against
     * @return {@code true} if this vector fits within the limit
     * @throws DomainValidationException if the limit is {@code null}
     */
    public boolean fitsWithin(ResourceVector limit) {
        if (limit == null) {
            throw new DomainValidationException("Limit must not be null");
        }
        return cpu <= limit.cpu && ramMb <= limit.ramMb && diskGb <= limit.diskGb;
    }

    /**
     * Adds another vector component-wise.
     *
     * @param other the vector to add
     * @return the component-wise sum
     * @throws DomainValidationException if the other vector is {@code null} or the sum overflows
     */
    public ResourceVector add(ResourceVector other) {
        if (other == null) {
            throw new DomainValidationException("Resource vector to add must not be null");
        }
        try {
            return new ResourceVector(
                    Math.addExact(cpu, other.cpu),
                    Math.addExact(ramMb, other.ramMb),
                    Math.addExact(diskGb, other.diskGb));
        } catch (ArithmeticException overflow) {
            throw new DomainValidationException("Resource vector addition overflows", overflow);
        }
    }

    /**
     * Subtracts another vector component-wise.
     *
     * @param other the vector to subtract
     * @return the component-wise difference
     * @throws DomainValidationException if the other vector is {@code null} or larger than this vector
     */
    public ResourceVector subtract(ResourceVector other) {
        if (other == null) {
            throw new DomainValidationException("Resource vector to subtract must not be null");
        }
        if (!other.fitsWithin(this)) {
            throw new DomainValidationException("Cannot subtract " + other + " from " + this);
        }
        return new ResourceVector(cpu - other.cpu, ramMb - other.ramMb, diskGb - other.diskGb);
    }
}
