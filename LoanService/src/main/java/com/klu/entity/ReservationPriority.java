package com.klu.entity;

/**
 * Priority tier within the reservation queue.
 * FACULTY members receive priority ahead of STUDENT borrowers while preserving FIFO within each tier.
 */
public enum ReservationPriority {
    FACULTY(1),
    STUDENT(2);

    private final int rank;

    ReservationPriority(int rank) {
        this.rank = rank;
    }

    public int getRank() {
        return rank;
    }
}
