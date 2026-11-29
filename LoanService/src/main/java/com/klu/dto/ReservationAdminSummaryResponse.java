package com.klu.dto;

import java.util.List;

public class ReservationAdminSummaryResponse {

    private long total;
    private long waiting;
    private long readyForPickup;
    private long completed;
    private long cancelled;
    private long expired;
    private List<ReservationResponse> reservations;

    public ReservationAdminSummaryResponse() {
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public long getWaiting() {
        return waiting;
    }

    public void setWaiting(long waiting) {
        this.waiting = waiting;
    }

    public long getReadyForPickup() {
        return readyForPickup;
    }

    public void setReadyForPickup(long readyForPickup) {
        this.readyForPickup = readyForPickup;
    }

    public long getCompleted() {
        return completed;
    }

    public void setCompleted(long completed) {
        this.completed = completed;
    }

    public long getCancelled() {
        return cancelled;
    }

    public void setCancelled(long cancelled) {
        this.cancelled = cancelled;
    }

    public long getExpired() {
        return expired;
    }

    public void setExpired(long expired) {
        this.expired = expired;
    }

    public List<ReservationResponse> getReservations() {
        return reservations;
    }

    public void setReservations(List<ReservationResponse> reservations) {
        this.reservations = reservations;
    }
}
