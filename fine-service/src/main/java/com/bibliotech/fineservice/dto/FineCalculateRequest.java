package com.bibliotech.fineservice.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public class FineCalculateRequest {
    @NotNull(message = "Rental ID is required")
    private Long rentalId;

    @NotNull(message = "Issue date is required")
    private LocalDate issueDate;

    @NotNull(message = "Return date is required")
    private LocalDate returnDate;

    public FineCalculateRequest() {}

    public FineCalculateRequest(Long rentalId, LocalDate issueDate, LocalDate returnDate) {
        this.rentalId = rentalId;
        this.issueDate = issueDate;
        this.returnDate = returnDate;
    }

    public Long getRentalId() { return rentalId; }
    public void setRentalId(Long rentalId) { this.rentalId = rentalId; }

    public LocalDate getIssueDate() { return issueDate; }
    public void setIssueDate(LocalDate issueDate) { this.issueDate = issueDate; }

    public LocalDate getReturnDate() { return returnDate; }
    public void setReturnDate(LocalDate returnDate) { this.returnDate = returnDate; }
}
