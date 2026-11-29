package com.klu.entity;

/**
 * Lifecycle statuses for a book reservation in the circulation queue.
 */
public enum ReservationStatus {
    WAITING,
    READY_FOR_PICKUP,
    COMPLETED,
    CANCELLED,
    EXPIRED
}
