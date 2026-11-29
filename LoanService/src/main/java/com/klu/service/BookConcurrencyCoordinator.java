package com.klu.service;

import com.klu.entity.BookQueueLock;
import com.klu.repository.BookQueueLockRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Serializes concurrent operations targeting the same bookId across both:
 * 1. JVM-level fair ReentrantLocks (acquired BEFORE starting DB transaction so subsequent callers read committed state).
 * 2. Database-level PESSIMISTIC_WRITE row locks on book_queue_locks (protects across multi-instance deployments).
 */
@Component
public class BookConcurrencyCoordinator {

    private final ConcurrentHashMap<Long, ReentrantLock> bookLocks = new ConcurrentHashMap<>();
    private final BookQueueLockRepository lockRepository;
    private final TransactionTemplate requiresNewTx;

    public BookConcurrencyCoordinator(
            BookQueueLockRepository lockRepository,
            PlatformTransactionManager transactionManager
    ) {
        this.lockRepository = lockRepository;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public <T> T executeWithBookLock(Long bookId, Supplier<T> action) {
        ReentrantLock lock = bookLocks.computeIfAbsent(bookId, id -> new ReentrantLock(true));
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    public void runWithBookLock(Long bookId, Runnable action) {
        executeWithBookLock(bookId, () -> {
            action.run();
            return null;
        });
    }

    /**
     * Acquires a pessimistic database row lock for the specified book inside the caller's active transaction.
     */
    public void lockBookRowInTransaction(Long bookId) {
        ensureLockRowExists(bookId);
        BookQueueLock row = lockRepository.findByBookIdForUpdate(bookId)
                .orElseGet(() -> lockRepository.save(new BookQueueLock(bookId)));
        row.setUpdatedAt(LocalDateTime.now());
        lockRepository.save(row);
    }

    private void ensureLockRowExists(Long bookId) {
        if (lockRepository.existsById(bookId)) {
            return;
        }
        try {
            requiresNewTx.executeWithoutResult(status -> {
                if (!lockRepository.existsById(bookId)) {
                    lockRepository.saveAndFlush(new BookQueueLock(bookId));
                }
            });
        } catch (DataIntegrityViolationException ignored) {
            // Another transaction inserted the anchor row concurrently; safe to lock via SELECT FOR UPDATE
        }
    }
}
