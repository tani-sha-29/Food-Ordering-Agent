package com.twiggy.genie.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class FoodOrder {
    @Id public UUID id;
    public Long userId;
    public String restaurantId;
    public String itemsJson;
    public int total;
    public int etaMinutes;
    public int prepMinutes;
    public Instant createdAt;
    public Instant cancelledAt;
}
