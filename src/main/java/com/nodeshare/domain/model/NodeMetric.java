package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * An immutable monitoring sample of a node: its status, CPU load percentage and used RAM at a point in time.
 */
public final class NodeMetric {

    /** Number of decimal places of a CPU load percentage. */
    public static final int CPU_LOAD_SCALE = 2;

    /** Lowest valid CPU load percentage. */
    public static final BigDecimal MIN_CPU_LOAD = new BigDecimal("0.00");

    /** Highest valid CPU load percentage. */
    public static final BigDecimal MAX_CPU_LOAD = new BigDecimal("100.00");

    private final Long id;

    private final Long nodeId;

    private final Instant recordedAt;

    private final NodeStatus status;

    private final BigDecimal cpuLoad;

    private final int ramUsedMb;

    private NodeMetric(
            Long id,
            Long nodeId,
            Instant recordedAt,
            NodeStatus status,
            BigDecimal cpuLoad,
            int ramUsedMb) {
        if (nodeId == null || nodeId <= 0) {
            throw new DomainValidationException("Metric node id must be positive");
        }
        if (recordedAt == null) {
            throw new DomainValidationException("Metric recording time must not be null");
        }
        if (status == null) {
            throw new DomainValidationException("Metric node status must not be null");
        }
        if (ramUsedMb < 0) {
            throw new DomainValidationException("Metric used RAM must not be negative");
        }
        this.id = id;
        this.nodeId = nodeId;
        this.recordedAt = recordedAt;
        this.status = status;
        this.cpuLoad = normalizeCpuLoad(cpuLoad);
        this.ramUsedMb = ramUsedMb;
    }

    /**
     * Records a new metric sample.
     *
     * @param nodeId the identifier of the sampled node
     * @param recordedAt the sampling time
     * @param status the node status at sampling time
     * @param cpuLoad the CPU load percentage between {@link #MIN_CPU_LOAD} and {@link #MAX_CPU_LOAD}
     * @param ramUsedMb the used RAM in megabytes
     * @return the new, not yet persisted metric
     * @throws DomainValidationException if any value is invalid
     */
    public static NodeMetric record(
            Long nodeId,
            Instant recordedAt,
            NodeStatus status,
            BigDecimal cpuLoad,
            int ramUsedMb) {
        return new NodeMetric(null, nodeId, recordedAt, status, cpuLoad, ramUsedMb);
    }

    /**
     * Rebuilds a persisted metric sample.
     *
     * @param id the persistent identifier, must be positive
     * @param nodeId the identifier of the sampled node
     * @param recordedAt the sampling time
     * @param status the node status at sampling time
     * @param cpuLoad the CPU load percentage
     * @param ramUsedMb the used RAM in megabytes
     * @return the reconstituted metric
     * @throws DomainValidationException if the identifier is not positive or any value is invalid
     */
    public static NodeMetric reconstitute(
            Long id,
            Long nodeId,
            Instant recordedAt,
            NodeStatus status,
            BigDecimal cpuLoad,
            int ramUsedMb) {
        if (id == null || id <= 0) {
            throw new DomainValidationException("Metric id must be positive");
        }
        return new NodeMetric(id, nodeId, recordedAt, status, cpuLoad, ramUsedMb);
    }

    private static BigDecimal normalizeCpuLoad(BigDecimal cpuLoad) {
        if (cpuLoad == null) {
            throw new DomainValidationException("CPU load must not be null");
        }
        if (cpuLoad.compareTo(MIN_CPU_LOAD) < 0 || cpuLoad.compareTo(MAX_CPU_LOAD) > 0) {
            throw new DomainValidationException(
                    "CPU load must be between " + MIN_CPU_LOAD + " and " + MAX_CPU_LOAD);
        }
        try {
            return cpuLoad.setScale(CPU_LOAD_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException scaleViolation) {
            throw new DomainValidationException(
                    "CPU load must have at most " + CPU_LOAD_SCALE + " decimal places", scaleViolation);
        }
    }

    /**
     * Returns the persistent identifier.
     *
     * @return the identifier, or {@code null} if the metric is not persisted yet
     */
    public Long id() {
        return id;
    }

    /**
     * Returns the sampled node identifier.
     *
     * @return the node identifier
     */
    public Long nodeId() {
        return nodeId;
    }

    /**
     * Returns the sampling time.
     *
     * @return the time the sample was recorded
     */
    public Instant recordedAt() {
        return recordedAt;
    }

    /**
     * Returns the node status at sampling time.
     *
     * @return the status
     */
    public NodeStatus status() {
        return status;
    }

    /**
     * Returns the CPU load percentage.
     *
     * @return the load with {@link #CPU_LOAD_SCALE} decimal places
     */
    public BigDecimal cpuLoad() {
        return cpuLoad;
    }

    /**
     * Returns the used RAM.
     *
     * @return the used RAM in megabytes
     */
    public int ramUsedMb() {
        return ramUsedMb;
    }

    @Override
    public String toString() {
        return "NodeMetric[id=" + id + ", nodeId=" + nodeId + ", recordedAt=" + recordedAt + ", status=" + status
                + ", cpuLoad=" + cpuLoad + ", ramUsedMb=" + ramUsedMb + "]";
    }
}
