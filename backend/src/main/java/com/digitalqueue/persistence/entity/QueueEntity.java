package com.digitalqueue.persistence.entity;

import com.digitalqueue.domain.QueueStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "queue")
public class QueueEntity {

    @Id
    private UUID id;

    @Column(name = "business_id", nullable = false)
    private UUID businessId;

    @Column(nullable = false)
    private String prefix;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QueueStatus status;

    @Column(name = "tv_display_key_hash")
    private String tvDisplayKeyHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "default_wait_minutes")
    private Integer defaultWaitMinutes;

    @Column(name = "wait_published_at")
    private Instant waitPublishedAt;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public void setBusinessId(UUID businessId) {
        this.businessId = businessId;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public void setStatus(QueueStatus status) {
        this.status = status;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public String getPrefix() {
        return prefix;
    }

    public QueueStatus getStatus() {
        return status;
    }

    public Integer getDefaultWaitMinutes() {
        return defaultWaitMinutes;
    }

    public void setDefaultWaitMinutes(Integer defaultWaitMinutes) {
        this.defaultWaitMinutes = defaultWaitMinutes;
    }

    public Instant getWaitPublishedAt() {
        return waitPublishedAt;
    }

    public void setWaitPublishedAt(Instant waitPublishedAt) {
        this.waitPublishedAt = waitPublishedAt;
    }
}