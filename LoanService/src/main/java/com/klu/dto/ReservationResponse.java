package com.klu.dto;

import com.klu.entity.BookReservation;
import com.klu.entity.NotificationStatus;
import com.klu.entity.ReservationPriority;
import com.klu.entity.ReservationStatus;

import java.time.LocalDateTime;

/**
 * Sanitized reservation DTO returned by REST APIs (no sensitive credentials or internal secrets).
 */
public class ReservationResponse {

    private Long id;
    private String reservationNumber;
    private Long bookId;
    private String bookTitle;
    private String bookAuthor;
    private Integer availableCopies;
    private Long userId;
    private String username;
    private LocalDateTime reservationDate;
    private Integer queuePosition;
    private Long totalWaitingInQueue;
    private ReservationPriority priority;
    private ReservationStatus status;
    private LocalDateTime assignedDate;
    private LocalDateTime expiryDate;
    private NotificationStatus notificationStatus;
    private Long assignedLoanId;
    private Long completedLoanId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public ReservationResponse() {
    }

    public static ReservationResponse fromEntity(
            BookReservation entity,
            BookSummaryDto book,
            long totalWaitingInQueue,
            boolean includeOwnerDetails
    ) {
        ReservationResponse dto = new ReservationResponse();
        dto.setId(entity.getId());
        dto.setReservationNumber(entity.getReservationNumber());
        dto.setBookId(entity.getBookId());
        dto.setBookTitle(book != null ? book.getTitle() : (entity.getBookTitle() != null ? entity.getBookTitle() : "Book #" + entity.getBookId()));
        dto.setBookAuthor(book != null ? book.getAuthor() : entity.getBookAuthor());
        dto.setAvailableCopies(book != null ? book.getAvailableCopies() : null);
        dto.setUserId(includeOwnerDetails ? entity.getUserId() : null);
        dto.setUsername(entity.getUsername());
        dto.setReservationDate(entity.getReservationDate());
        dto.setQueuePosition(entity.getQueuePosition());
        dto.setTotalWaitingInQueue(totalWaitingInQueue);
        dto.setPriority(entity.getPriority());
        dto.setStatus(entity.getStatus());
        dto.setAssignedDate(entity.getAssignedDate());
        dto.setExpiryDate(entity.getExpiryDate());
        dto.setNotificationStatus(entity.getNotificationStatus());
        dto.setAssignedLoanId(includeOwnerDetails ? entity.getAssignedLoanId() : null);
        dto.setCompletedLoanId(includeOwnerDetails ? entity.getCompletedLoanId() : null);
        dto.setCreatedAt(entity.getCreatedAt());
        dto.setUpdatedAt(entity.getUpdatedAt());
        return dto;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getReservationNumber() {
        return reservationNumber;
    }

    public void setReservationNumber(String reservationNumber) {
        this.reservationNumber = reservationNumber;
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

    public String getBookAuthor() {
        return bookAuthor;
    }

    public void setBookAuthor(String bookAuthor) {
        this.bookAuthor = bookAuthor;
    }

    public Integer getAvailableCopies() {
        return availableCopies;
    }

    public void setAvailableCopies(Integer availableCopies) {
        this.availableCopies = availableCopies;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public LocalDateTime getReservationDate() {
        return reservationDate;
    }

    public void setReservationDate(LocalDateTime reservationDate) {
        this.reservationDate = reservationDate;
    }

    public Integer getQueuePosition() {
        return queuePosition;
    }

    public void setQueuePosition(Integer queuePosition) {
        this.queuePosition = queuePosition;
    }

    public Long getTotalWaitingInQueue() {
        return totalWaitingInQueue;
    }

    public void setTotalWaitingInQueue(Long totalWaitingInQueue) {
        this.totalWaitingInQueue = totalWaitingInQueue;
    }

    public ReservationPriority getPriority() {
        return priority;
    }

    public void setPriority(ReservationPriority priority) {
        this.priority = priority;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public void setStatus(ReservationStatus status) {
        this.status = status;
    }

    public LocalDateTime getAssignedDate() {
        return assignedDate;
    }

    public void setAssignedDate(LocalDateTime assignedDate) {
        this.assignedDate = assignedDate;
    }

    public LocalDateTime getExpiryDate() {
        return expiryDate;
    }

    public void setExpiryDate(LocalDateTime expiryDate) {
        this.expiryDate = expiryDate;
    }

    public NotificationStatus getNotificationStatus() {
        return notificationStatus;
    }

    public void setNotificationStatus(NotificationStatus notificationStatus) {
        this.notificationStatus = notificationStatus;
    }

    public Long getAssignedLoanId() {
        return assignedLoanId;
    }

    public void setAssignedLoanId(Long assignedLoanId) {
        this.assignedLoanId = assignedLoanId;
    }

    public Long getCompletedLoanId() {
        return completedLoanId;
    }

    public void setCompletedLoanId(Long completedLoanId) {
        this.completedLoanId = completedLoanId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
