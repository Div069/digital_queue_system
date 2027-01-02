package com.digitalqueue.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "counter")
public class CounterEntity {

    @Id
    private UUID id;

    @Column(name = "queue_id", nullable = false)
    private UUID queueId;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false)
    private boolean active;

    @Column(nullable = false)
    private int position;

    public UUID getId() {
        return id;
    }

    public UUID getQueueId() {
        return queueId;
    }

    public String getLabel() {
        return label;
    }

    public boolean isActive() {
        return active;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public void setQueueId(UUID queueId) {
        this.queueId = queueId;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}