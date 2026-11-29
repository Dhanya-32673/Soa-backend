package com.klu.dto;

import com.klu.entity.ReservationNotification;

import java.time.LocalDateTime;

public class ReservationNotificationResponse {

    private Long id;
    private Long reservationId;
    private Long bookId;
    private String bookTitle;
    private String notificationType;
    private String message;
    private LocalDateTime pickupDeadline;
    private boolean read;
    private LocalDateTime createdAt;

    public ReservationNotificationResponse() {
    }

    public static ReservationNotificationResponse fromEntity(ReservationNotification entity) {
        ReservationNotificationResponse dto = new ReservationNotificationResponse();
        dto.setId(entity.getId());
        dto.setReservationId(entity.getReservationId());
        dto.setBookId(entity.getBookId());
        dto.setBookTitle(entity.getBookTitle());
        dto.setNotificationType(entity.getNotificationType());
        dto.setMessage(entity.getMessage());
        dto.setPickupDeadline(entity.getPickupDeadline());
        dto.setRead(entity.isRead());
        dto.setCreatedAt(entity.getCreatedAt());
        return dto;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getReservationId() {
        return reservationId;
    }

    public void setReservationId(Long reservationId) {
        this.reservationId = reservationId;
    }

    public Long getBookId() {
        return bookId;
    }

    public void setBookId(Long bookId) {
        this.bookId = bookId;
    }

    public String getBookTitle() {
        return bookTitle;
    }

    public void setBookTitle(String bookTitle) {
        this.bookTitle = bookTitle;
    }

    public String getNotificationType() {
        return notificationType;
    }

    public void setNotificationType(String notificationType) {
        this.notificationType = notificationType;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public LocalDateTime getPickupDeadline() {
        return pickupDeadline;
    }

    public void setPickupDeadline(LocalDateTime pickupDeadline) {
        this.pickupDeadline = pickupDeadline;
    }

    public boolean isRead() {
        return read;
    }

    public void setRead(boolean read) {
        this.read = read;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
