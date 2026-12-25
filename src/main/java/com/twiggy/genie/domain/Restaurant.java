package com.twiggy.genie.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "restaurants")
public class Restaurant {
    @Id public String id;
    public String name;
    public String city;
    public String cuisine;
    public String description;
    public double lat;
    public double lng;
    public double rating;
    @Column(name = "open_hours") public String openHours;
    @Column(name = "is_open") public boolean isOpen;
    public int priceBand;
}
