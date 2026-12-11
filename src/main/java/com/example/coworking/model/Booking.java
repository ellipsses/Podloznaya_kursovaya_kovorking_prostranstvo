package com.example.coworking.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.math.BigDecimal;

@Entity
@Getter
@Setter
@Table(name = "bookings")
public class Booking {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "workspace_id")
    private Workspace workspace;
    private Instant startAt;
    private Instant endAt;
    private int guestsCount;
    @Enumerated(EnumType.STRING)
    private BookingStatus status;
    private BigDecimal pricePerHour;
    private int discountPercent;
    private BigDecimal totalPrice;
    private BigDecimal penaltyAmount = BigDecimal.ZERO;
    private String reason;
    @Enumerated(EnumType.STRING)
    private BookingStatus statusBeforeRequest;
    private String requestReason;
    private String requestDecision;
    private Instant createdAt;
    @Version
    private long version;
}
