package com.nodeshare.infrastructure.persistence.entity;

import com.nodeshare.domain.model.ServiceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * JPA entity mapping the {@code offers} table with lazy hosting-node association.
 */
@Entity
@Table(name = "offers")
public class OfferEntity extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "node_id", nullable = false)
    private NodeEntity node;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_type", nullable = false, length = 24)
    private ServiceType serviceType;

    @Column(name = "hourly_rate", nullable = false, precision = 12, scale = 4)
    private BigDecimal hourlyRate;

    @Column(name = "max_cpu", nullable = false)
    private int maxCpu;

    @Column(name = "max_ram", nullable = false)
    private int maxRam;

    @Column(name = "max_disk", nullable = false)
    private int maxDisk;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    public OfferEntity() {
    }

    public NodeEntity getNode() {
        return node;
    }

    public void setNode(NodeEntity node) {
        this.node = node;
    }

    public ServiceType getServiceType() {
        return serviceType;
    }

    public void setServiceType(ServiceType serviceType) {
        this.serviceType = serviceType;
    }

    public BigDecimal getHourlyRate() {
        return hourlyRate;
    }

    public void setHourlyRate(BigDecimal hourlyRate) {
        this.hourlyRate = hourlyRate;
    }

    public int getMaxCpu() {
        return maxCpu;
    }

    public void setMaxCpu(int maxCpu) {
        this.maxCpu = maxCpu;
    }

    public int getMaxRam() {
        return maxRam;
    }

    public void setMaxRam(int maxRam) {
        this.maxRam = maxRam;
    }

    public int getMaxDisk() {
        return maxDisk;
    }

    public void setMaxDisk(int maxDisk) {
        this.maxDisk = maxDisk;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
