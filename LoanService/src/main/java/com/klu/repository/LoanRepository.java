package com.klu.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.klu.entity.Loan;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Loan l WHERE l.loanId = :id")
    Optional<Loan> findByIdForUpdate(@Param("id") Long id);

    List<Loan> findByUserId(Long userId);

    List<Loan> findByBookId(Long bookId);

    boolean existsByUserIdAndBookIdAndStatus(Long userId, Long bookId, String status);

    List<Loan> findByStatus(String status);

    List<Loan> findByUserIdAndStatus(Long userId, String status);
}
