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
import jakarta.persistence.Version;

/**
 * JPA entity mapping the {@code nodes} table with lazy owner association and optimistic version.
 */
@Entity
@Table(name = "nodes")
public class NodeEntity extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private UserEntity owner;

    @Column(name = "cpu_units", nullable = false)
    private int cpuUnits;

    @Column(name = "ram_mb", nullable = false)
    private int ramMb;

    @Column(name = "disk_gb", nullable = false)
    private int diskGb;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private NodeStatus status;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public NodeEntity() {
    }

    public UserEntity getOwner() {
        return owner;
    }

    public void setOwner(UserEntity owner) {
        this.owner = owner;
    }

    public int getCpuUnits() {
        return cpuUnits;
    }

    public void setCpuUnits(int cpuUnits) {
        this.cpuUnits = cpuUnits;
    }

    public int getRamMb() {
        return ramMb;
    }

    public void setRamMb(int ramMb) {
        this.ramMb = ramMb;
    }

    public int getDiskGb() {
        return diskGb;
    }

    public void setDiskGb(int diskGb) {
        this.diskGb = diskGb;
    }

    public NodeStatus getStatus() {
        return status;
    }

    public void setStatus(NodeStatus status) {
        this.status = status;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
