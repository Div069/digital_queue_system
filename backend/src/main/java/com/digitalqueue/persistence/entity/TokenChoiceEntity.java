package com.digitalqueue.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "token_choice")
public class TokenChoiceEntity {

    @Id
    private UUID id;

    @Column(name = "token_id")
    private UUID tokenId;

    @Column(name = "choice_id")
    private UUID choiceId;

    @Column(name = "name")
    private String name;

    @Column(name = "price_minor")
    private Integer priceMinor;

    @Column(name = "quantity")
    private int quantity;

    @Column(name = "position")
    private int position;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getTokenId() {
        return tokenId;
    }

    public void setTokenId(UUID tokenId) {
        this.tokenId = tokenId;
    }

    public UUID getChoiceId() {
        return choiceId;
    }

    public void setChoiceId(UUID choiceId) {
        this.choiceId = choiceId;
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

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }
}
