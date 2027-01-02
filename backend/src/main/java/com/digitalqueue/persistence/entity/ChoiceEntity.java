package com.digitalqueue.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "choice")
public class ChoiceEntity {

    @Id
    private UUID id;

    @Column(name = "question_id")
    private UUID questionId;

    @Column(name = "name")
    private String name;

    @Column(name = "price_minor")
    private Integer priceMinor;

    @Column(name = "minutes")
    private Integer minutes;

    @Column(name = "available")
    private boolean available;

    @Column(name = "position")
    private int position;

    @Column(name = "archived")
    private boolean archived;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getQuestionId() {
        return questionId;
    }

    public void setQuestionId(UUID questionId) {
        this.questionId = questionId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getPriceMinor() {
        return priceMinor;
    }

    public void setPriceMinor(Integer priceMinor) {
        this.priceMinor = priceMinor;
    }

    public Integer getMinutes() {
        return minutes;
    }

    public void setMinutes(Integer minutes) {
        this.minutes = minutes;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }
}
