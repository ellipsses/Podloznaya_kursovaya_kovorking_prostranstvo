package com.example.coworking.model;

import java.util.Set;

public enum BookingStatus {
    NEW, CONFIRMED, CANCEL_REQUESTED, COMPLETED, CANCELLED;

    public static final Set<BookingStatus> OCCUPYING = Set.of(NEW, CONFIRMED, CANCEL_REQUESTED);
}
