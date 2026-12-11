package com.example.coworking.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Getter
@Setter
@Table(name = "notifications")
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    private Long bookingId;
    private String workspaceName;
    private String decision;
    private BigDecimal penaltyAmount;
    private Instant createdAt;
    @Column(name = "is_read")
    private boolean read;
}
