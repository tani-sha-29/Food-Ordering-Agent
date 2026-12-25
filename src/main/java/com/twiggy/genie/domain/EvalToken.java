package com.twiggy.genie.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "eval_tokens")
public class EvalToken {
    @Id public String tokenHash;
    public Long userId;
    public Instant createdAt;
}
