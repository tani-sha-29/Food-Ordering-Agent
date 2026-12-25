package com.twiggy.genie.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String email;
    public String passwordHash;
    public String address;
    public String city;
    public Double lat;
    public Double lng;
    public String diet;
    public String allergens = "";
    public int budget;

    public java.util.List<String> allergenList() {
        return allergens.isBlank() ? java.util.List.of() : java.util.List.of(allergens.split(";"));
    }
}
