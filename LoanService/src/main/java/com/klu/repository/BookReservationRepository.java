package com.klu.repository;

import com.klu.entity.BookReservation;
import com.klu.entity.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface BookReservationRepository extends JpaRepository<BookReservation, Long> {

    boolean existsByUserIdAndBookIdAndStatusIn(
            Long userId,
            Long bookId,
            Collection<ReservationStatus> statuses
    );

    boolean existsByAssignedLoanId(Long assignedLoanId);

    List<BookReservation> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    List<BookReservation> findAllByOrderByCreatedAtDescIdDesc();

    @Query("""
        SELECT r FROM BookReservation r
        WHERE r.bookId = :bookId
          AND r.status = com.klu.entity.ReservationStatus.WAITING
        ORDER BY CASE WHEN r.priority = com.klu.entity.ReservationPriority.FACULTY THEN 1 ELSE 2 END ASC,
                 r.createdAt ASC,
                 r.id ASC
        """)
    List<BookReservation> findWaitingQueueByBookId(@Param("bookId") Long bookId);

    @Query("""
        SELECT r FROM BookReservation r
        WHERE r.status = com.klu.entity.ReservationStatus.WAITING
        ORDER BY r.bookId ASC,
                 CASE WHEN r.priority = com.klu.entity.ReservationPriority.FACULTY THEN 1 ELSE 2 END ASC,
                 r.createdAt ASC,
                 r.id ASC
        """)
    List<BookReservation> findAllWaitingOrdered();

    @Query("""
        SELECT r FROM BookReservation r
        WHERE r.bookId = :bookId
          AND r.status IN (
            com.klu.entity.ReservationStatus.READY_FOR_PICKUP,
            com.klu.entity.ReservationStatus.WAITING
          )
        ORDER BY CASE WHEN r.status = com.klu.entity.ReservationStatus.READY_FOR_PICKUP THEN 0 ELSE 1 END ASC,
                 CASE WHEN r.priority = com.klu.entity.ReservationPriority.FACULTY THEN 1 ELSE 2 END ASC,
                 r.createdAt ASC,
                 r.id ASC
        """)
    List<BookReservation> findActiveQueueByBookId(@Param("bookId") Long bookId);

    List<BookReservation> findByStatusAndExpiryDateBefore(
            ReservationStatus status,
            LocalDateTime cutoff
    );

    List<BookReservation> findByBookIdAndStatusAndExpiryDateBefore(
            Long bookId,
            ReservationStatus status,
            LocalDateTime cutoff
    );

    @Query("""
        SELECT r.bookId, COUNT(r)
        FROM BookReservation r
        WHERE r.status = com.klu.entity.ReservationStatus.WAITING
        GROUP BY r.bookId
        """)
    List<Object[]> countWaitingGroupedByBookId();

    long countByStatus(ReservationStatus status);

    long countByBookIdAndStatus(Long bookId, ReservationStatus status);
}
