package com.digitalqueue.persistence.entity;

import com.digitalqueue.domain.TokenStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;

/** Updates write changed columns only, so setting a timer can't undo a call made at the same moment. */
@Entity
@DynamicUpdate
@Table(name = "token")
public class TokenEntity {

    @Id
    private UUID id;

    @Column(name = "queue_id", nullable = false)
    private UUID queueId;

    @Column(name = "service_date", nullable = false)
    private LocalDate serviceDate;

    @Column(name = "daily_seq", nullable = false)
    private int dailySeq;

    @Column(name = "display_number", nullable = false)
    private String displayNumber;

    @Column(name = "phone_hash", nullable = false)
    private String phoneHash;

    @Column(name = "display_name")
    private String displayName;

    @Column(name = "service_note")
    private String serviceNote;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TokenStatus status;

    @Column(name = "sort_score", nullable = false)
    private long sortScore;

    @Column(name = "counter_id")
    private UUID counterId;

    @Column(name = "customer_access_secret_hash", nullable = false)
    private String customerAccessSecretHash;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "called_at")
    private Instant calledAt;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "served_at")
    private Instant servedAt;

    @Column(name = "no_show_count", nullable = false)
    private int noShowCount;

    @Column(name = "wait_estimate_seconds")
    private Integer waitEstimateSeconds;

    @Column(name = "wait_finalized_at")
    private Instant waitFinalizedAt;

    @Column(name = "prep_estimate_seconds")
    private Integer prepEstimateSeconds;

    @Column(name = "prep_started_at")
    private Instant prepStartedAt;

    @Column(name = "assigned_counter_id")
    private UUID assignedCounterId;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getQueueId() {
        return queueId;
    }

    public void setQueueId(UUID queueId) {
        this.queueId = queueId;
    }

    public LocalDate getServiceDate() {
        return serviceDate;
    }

    public void setServiceDate(LocalDate serviceDate) {
        this.serviceDate = serviceDate;
    }

    public int getDailySeq() {
        return dailySeq;
    }

    public void setDailySeq(int dailySeq) {
        this.dailySeq = dailySeq;
    }

    public String getDisplayNumber() {
        return displayNumber;
    }

    public void setDisplayNumber(String displayNumber) {
        this.displayNumber = displayNumber;
    }

    public String getPhoneHash() {
        return phoneHash;
    }

    public void setPhoneHash(String phoneHash) {
        this.phoneHash = phoneHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getServiceNote() {
        return serviceNote;
    }

    public void setServiceNote(String serviceNote) {
        this.serviceNote = serviceNote;
    }

    public TokenStatus getStatus() {
        return status;
    }

    public void setStatus(TokenStatus status) {
        this.status = status;
    }

    public long getSortScore() {
        return sortScore;
    }

    public void setSortScore(long sortScore) {
        this.sortScore = sortScore;
    }

    public UUID getCounterId() {
        return counterId;
    }

    public void setCounterId(UUID counterId) {
        this.counterId = counterId;
    }

    public String getCustomerAccessSecretHash() {
        return customerAccessSecretHash;
    }

    public void setCustomerAccessSecretHash(String customerAccessSecretHash) {
        this.customerAccessSecretHash = customerAccessSecretHash;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }

    public void setJoinedAt(Instant joinedAt) {
        this.joinedAt = joinedAt;
    }

    public Instant getCalledAt() {
        return calledAt;
    }

    public void setCalledAt(Instant calledAt) {
        this.calledAt = calledAt;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(Instant verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public Instant getServedAt() {
        return servedAt;
    }

    public void setServedAt(Instant servedAt) {
        this.servedAt = servedAt;
    }

    public int getNoShowCount() {
        return noShowCount;
    }

    public void setNoShowCount(int noShowCount) {
        this.noShowCount = noShowCount;
    }

    public Integer getWaitEstimateSeconds() {
        return waitEstimateSeconds;
    }

    public void setWaitEstimateSeconds(Integer waitEstimateSeconds) {
        this.waitEstimateSeconds = waitEstimateSeconds;
    }

    public Instant getWaitFinalizedAt() {
        return waitFinalizedAt;
    }

    public void setWaitFinalizedAt(Instant waitFinalizedAt) {
        this.waitFinalizedAt = waitFinalizedAt;
    }

    public Integer getPrepEstimateSeconds() {
        return prepEstimateSeconds;
    }

    public void setPrepEstimateSeconds(Integer prepEstimateSeconds) {
        this.prepEstimateSeconds = prepEstimateSeconds;
    }

    public Instant getPrepStartedAt() {
        return prepStartedAt;
    }

    public void setPrepStartedAt(Instant prepStartedAt) {
        this.prepStartedAt = prepStartedAt;
    }

    public UUID getAssignedCounterId() {
        return assignedCounterId;
    }

    public void setAssignedCounterId(UUID assignedCounterId) {
        this.assignedCounterId = assignedCounterId;
    }
}