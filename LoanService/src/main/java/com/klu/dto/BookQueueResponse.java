package com.klu.dto;

import java.util.List;

public class BookQueueResponse {

    private Long bookId;
    private String bookTitle;
    private String bookAuthor;
    private int availableCopies;
    private long waitingCount;
    private long readyForPickupCount;
    private List<ReservationResponse> queue;

    public BookQueueResponse() {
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

    public int getAvailableCopies() {
        return availableCopies;
    }

    public void setAvailableCopies(int availableCopies) {
        this.availableCopies = availableCopies;
    }

    public long getWaitingCount() {
        return waitingCount;
    }

    public void setWaitingCount(long waitingCount) {
        this.waitingCount = waitingCount;
    }

    public long getReadyForPickupCount() {
        return readyForPickupCount;
    }

    public void setReadyForPickupCount(long readyForPickupCount) {
        this.readyForPickupCount = readyForPickupCount;
    }

    public List<ReservationResponse> getQueue() {
        return queue;
    }

    public void setQueue(List<ReservationResponse> queue) {
        this.queue = queue;
    }
}
