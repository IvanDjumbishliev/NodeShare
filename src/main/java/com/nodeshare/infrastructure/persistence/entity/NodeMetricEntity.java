package com.nodeshare.infrastructure.persistence.entity;

import com.nodeshare.domain.model.NodeStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * JPA entity mapping the {@code node_metrics} table with lazy node association.
 */
@Entity
@Table(name = "node_metrics")
public class NodeMetricEntity extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "node_id", nullable = false)
    private NodeEntity node;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private NodeStatus status;

    @Column(name = "cpu_load", nullable = false, precision = 5, scale = 2)
    private BigDecimal cpuLoad;

    @Column(name = "ram_used", nullable = false)
    private int ramUsed;

    public NodeMetricEntity() {
    }

    public NodeEntity getNode() {
        return node;
    }

    public void setNode(NodeEntity node) {
        this.node = node;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(Instant recordedAt) {
        this.recordedAt = recordedAt;
    }

    public NodeStatus getStatus() {
        return status;
    }

    public void setStatus(NodeStatus status) {
        this.status = status;
    }

    public BigDecimal getCpuLoad() {
        return cpuLoad;
    }

    public void setCpuLoad(BigDecimal cpuLoad) {
        this.cpuLoad = cpuLoad;
    }

    public int getRamUsed() {
        return ramUsed;
    }

    public void setRamUsed(int ramUsed) {
        this.ramUsed = ramUsed;
    }
}
