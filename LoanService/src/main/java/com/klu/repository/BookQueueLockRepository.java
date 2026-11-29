package com.klu.repository;

import com.klu.entity.BookQueueLock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface BookQueueLockRepository extends JpaRepository<BookQueueLock, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM BookQueueLock l WHERE l.bookId = :bookId")
    Optional<BookQueueLock> findByBookIdForUpdate(@Param("bookId") Long bookId);
}
