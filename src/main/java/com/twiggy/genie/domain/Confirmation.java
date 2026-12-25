package com.twiggy.genie.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_confirmations")
public class Confirmation {
    @Id public UUID confirmationId;
    public Long userId;
    public String cartSnapshotHash;
    public int total;
    public Instant expiresAt;
    public Instant usedAt;
}
