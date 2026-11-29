package com.klu.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Lightweight per-book lock anchor row enabling database pessimistic row locking
 * across concurrent reservations, returns, pickups, and expiry sweeps.
 */
@Entity
@Table(name = "book_queue_locks")
public class BookQueueLock {

    @Id
    @Column(name = "book_id")
    private Long bookId;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public BookQueueLock() {
    }

    public BookQueueLock(Long bookId) {
        this.bookId = bookId;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getBookId() {
        return bookId;
    }

    public void setBookId(Long bookId) {
        this.bookId = bookId;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
