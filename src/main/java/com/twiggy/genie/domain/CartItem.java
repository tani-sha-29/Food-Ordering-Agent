package com.twiggy.genie.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cart_items")
public class CartItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public Long cartId;
    public String dishId;
    public int quantity;
}
