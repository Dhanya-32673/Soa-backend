package com.klu.dto;

import com.klu.entity.Loan;

public class ReservationPickupResponse {

    private String message;
    private ReservationResponse reservation;
    private Loan loan;

    public ReservationPickupResponse() {
    }

    public ReservationPickupResponse(String message, ReservationResponse reservation, Loan loan) {
        this.message = message;
        this.reservation = reservation;
        this.loan = loan;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public ReservationResponse getReservation() {
        return reservation;
    }

    public void setReservation(ReservationResponse reservation) {
        this.reservation = reservation;
    }

    public Loan getLoan() {
        return loan;
    }

    public void setLoan(Loan loan) {
        this.loan = loan;
    }
}
