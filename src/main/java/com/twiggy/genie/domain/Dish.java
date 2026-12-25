package com.twiggy.genie.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "menu_items")
public class Dish {
    @Id public String id;
    public String restaurantId;
    public String name;
    public String vegType;
    public boolean jainFriendly;
    public int spiceLevel;
    public String allergens;
    public int price;
    public int prepMinutes;
    public double rating;

    public java.util.List<String> allergenList() {
        return allergens.isBlank() ? java.util.List.of() : java.util.List.of(allergens.split(";"));
    }
}
