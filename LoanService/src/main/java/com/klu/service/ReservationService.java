package com.klu.service;

import com.klu.dto.BookQueueResponse;
import com.klu.dto.BookSummaryDto;
import com.klu.dto.ReservationAdminSummaryResponse;
import com.klu.dto.ReservationNotificationResponse;
import com.klu.dto.ReservationPickupResponse;
import com.klu.dto.ReservationResponse;
import com.klu.entity.BookReservation;
import com.klu.entity.Loan;
import com.klu.entity.NotificationStatus;
import com.klu.entity.ReservationNotification;
import com.klu.entity.ReservationPriority;
import com.klu.entity.ReservationStatus;
import com.klu.exception.ReservationException;
import com.klu.repository.BookReservationRepository;
import com.klu.repository.LoanRepository;
import com.klu.repository.ReservationNotificationRepository;
import com.klu.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);
    private static final DateTimeFormatter RES_NUM_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final EnumSet<ReservationStatus> ACTIVE_STATUSES =
            EnumSet.of(ReservationStatus.WAITING, ReservationStatus.READY_FOR_PICKUP);

    private final BookReservationRepository reservationRepository;
    private final LoanRepository loanRepository;
    private final ReservationNotificationRepository notificationRepository;
    private final BookCatalogClient bookCatalogClient;
    private final BookConcurrencyCoordinator concurrencyCoordinator;
    private final TransactionTemplate txTemplate;

    @Value("${reservation.pickup-expiry-hours:48}")
    private long pickupExpiryHours;

    @Value("${reservation.pickup-expiry-minutes:0}")
    private long pickupExpiryMinutesOverride;

    public ReservationService(
            BookReservationRepository reservationRepository,
            LoanRepository loanRepository,
            ReservationNotificationRepository notificationRepository,
            BookCatalogClient bookCatalogClient,
            BookConcurrencyCoordinator concurrencyCoordinator,
            PlatformTransactionManager transactionManager
    ) {
        this.reservationRepository = reservationRepository;
        this.loanRepository = loanRepository;
        this.notificationRepository = notificationRepository;
        this.bookCatalogClient = bookCatalogClient;
        this.concurrencyCoordinator = concurrencyCoordinator;
        this.txTemplate = new TransactionTemplate(transactionManager);
    }

    // =========================================================================
    // A. CREATE RESERVATION (Unavailable books only, priority + FIFO)
    // =========================================================================

    public ReservationResponse createReservation(Long bookId, UserPrincipal caller) {
        if (bookId == null || bookId <= 0) {
            throw new ReservationException(HttpStatus.BAD_REQUEST, "Invalid book ID");
        }
        Long userId = requireAuthenticatedUserId(caller);

        // Verify book existence & zero copies, plus valid user in UserService
        BookSummaryDto book = bookCatalogClient.getBook(bookId);
        if (book.getAvailableCopies() > 0) {
            throw new ReservationException(
                    HttpStatus.CONFLICT,
                    "Book currently has " + book.getAvailableCopies()
                            + " available copies. Please borrow directly instead of reserving."
            );
        }
        bookCatalogClient.verifyUserExists(userId);

        return concurrencyCoordinator.executeWithBookLock(bookId, () ->
                txTemplate.execute(status -> {
                    concurrencyCoordinator.lockBookRowInTransaction(bookId);

                    if (loanRepository.existsByUserIdAndBookIdAndStatus(userId, bookId, "BORROWED")) {
                        throw new ReservationException(
                                HttpStatus.CONFLICT,
                                "You already have an active loan for this book"
                        );
                    }

                    if (reservationRepository.existsByUserIdAndBookIdAndStatusIn(userId, bookId, ACTIVE_STATUSES)) {
                        throw new ReservationException(
                                HttpStatus.CONFLICT,
                                "You already have an active reservation for this book"
                        );
                    }

                    ReservationPriority priority = resolvePriority(caller.getRole());

                    BookReservation reservation = new BookReservation();
                    reservation.setReservationNumber(generateReservationNumber());
                    reservation.setBookId(bookId);
                    reservation.setBookTitle(book.getTitle());
                    reservation.setBookAuthor(book.getAuthor());
                    reservation.setUserId(userId);
                    reservation.setUsername(caller.getUsername());
                    reservation.setReservationDate(LocalDateTime.now());
                    reservation.setPriority(priority);
                    reservation.setStatus(ReservationStatus.WAITING);
                    reservation.setNotificationStatus(NotificationStatus.NONE);

                    BookReservation saved = reservationRepository.saveAndFlush(reservation);
                    recalculateWaitingPositions(bookId);

                    BookReservation refreshed = reservationRepository.findById(saved.getId()).orElse(saved);
                    long waitingCount = reservationRepository.countByBookIdAndStatus(bookId, ReservationStatus.WAITING);

                    log.info("Created reservation {} for book {} by user {} ({}) at queue position {}",
                            refreshed.getReservationNumber(), bookId, userId, priority, refreshed.getQueuePosition());

                    return ReservationResponse.fromEntity(refreshed, book, waitingCount, true);
                })
        );
    }

    // =========================================================================
    // B. READ QUERIES (User, Book Queue, Reservation Details, Summary)
    // =========================================================================

    public List<ReservationResponse> getMyReservations(UserPrincipal caller) {
        Long userId = requireAuthenticatedUserId(caller);
        processExpiredReservations();

        List<BookReservation> list = reservationRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId);
        Map<Long, Long> waitingCounts = getWaitingSummaryMap();
        return list.stream()
                .map(res -> ReservationResponse.fromEntity(
                        res,
                        null,
                        waitingCounts.getOrDefault(res.getBookId(), 0L),
                        true
                ))
                .toList();
    }

    public BookQueueResponse getBookQueue(Long bookId, UserPrincipal caller) {
        if (bookId == null || bookId <= 0) {
            throw new ReservationException(HttpStatus.BAD_REQUEST, "Invalid book ID");
        }
        processExpiredReservationsForBook(bookId);

        BookSummaryDto book = bookCatalogClient.getBook(bookId);
        boolean includeOwner = caller != null && caller.isLibrarian();

        List<BookReservation> activeQueue = reservationRepository.findActiveQueueByBookId(bookId);
        long waitingCount = activeQueue.stream()
                .filter(r -> r.getStatus() == ReservationStatus.WAITING)
                .count();
        long readyCount = activeQueue.stream()
                .filter(r -> r.getStatus() == ReservationStatus.READY_FOR_PICKUP)
                .count();

        List<ReservationResponse> queueItems = activeQueue.stream()
                .map(r -> ReservationResponse.fromEntity(
                        r,
                        book,
                        waitingCount,
                        includeOwner || (caller != null && caller.getUserId() != null && caller.getUserId().equals(r.getUserId()))
                ))
                .toList();

        BookQueueResponse response = new BookQueueResponse();
        response.setBookId(bookId);
        response.setBookTitle(book.getTitle());
        response.setBookAuthor(book.getAuthor());
        response.setAvailableCopies(book.getAvailableCopies());
        response.setWaitingCount(waitingCount);
        response.setReadyForPickupCount(readyCount);
        response.setQueue(queueItems);
        return response;
    }

    public ReservationResponse getReservationById(Long reservationId, UserPrincipal caller) {
        Long callerId = requireAuthenticatedUserId(caller);
        BookReservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ReservationException(
                        HttpStatus.NOT_FOUND,
                        "Reservation not found with id: " + reservationId
                ));

        if (!caller.isLibrarian() && !reservation.getUserId().equals(callerId)) {
            throw new ReservationException(
                    HttpStatus.FORBIDDEN,
                    "You are not authorized to view another user's reservation"
            );
        }

        long waitingCount = reservationRepository.countByBookIdAndStatus(
                reservation.getBookId(),
                ReservationStatus.WAITING
        );
        return ReservationResponse.fromEntity(reservation, null, waitingCount, true);
    }

    public Map<Long, Long> getWaitingSummaryMap() {
        List<Object[]> rows = reservationRepository.countWaitingGroupedByBookId();
        Map<Long, Long> summary = new LinkedHashMap<>();
        for (Object[] row : rows) {
            if (row != null && row.length >= 2 && row[0] instanceof Number bookId && row[1] instanceof Number cnt) {
                summary.put(bookId.longValue(), cnt.longValue());
            }
        }
        return summary;
    }

    // =========================================================================
    // C. AUTOMATIC ASSIGNMENT AFTER BOOK RETURN (Called inside LoanService lock/tx)
    // =========================================================================

    /**
     * Checks the priority queue for the returned book inside an already locked per-book transaction.
     *
     * @return true if the returned physical copy was claimed by a WAITING reservation (so BookService stock stays held);
     *         false if no eligible user is waiting (so LoanService should increment BookService stock as normal).
     */
    public boolean assignReturnedCopyIfWaitingInLockedTx(Long bookId, Long returnedLoanId) {
        concurrencyCoordinator.lockBookRowInTransaction(bookId);

        // Idempotency guard: prevent double assignment if returnLoanId was already processed
        if (returnedLoanId != null && reservationRepository.existsByAssignedLoanId(returnedLoanId)) {
            log.info("Return loan {} already assigned a reservation; skipping duplicate assignment.", returnedLoanId);
            return true;
        }

        return promoteNextEligibleWaitingReservationInTx(bookId, returnedLoanId);
    }

    // =========================================================================
    // D. RESERVATION CANCELLATION (WAITING & READY_FOR_PICKUP)
    // =========================================================================

    public ReservationResponse cancelReservation(Long reservationId, UserPrincipal caller) {
        Long callerId = requireAuthenticatedUserId(caller);
        BookReservation initial = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ReservationException(
                        HttpStatus.NOT_FOUND,
                        "Reservation not found with id: " + reservationId
                ));

        if (!caller.isLibrarian() && !initial.getUserId().equals(callerId)) {
            throw new ReservationException(
                    HttpStatus.FORBIDDEN,
                    "You are not authorized to cancel another user's reservation"
            );
        }

        return concurrencyCoordinator.executeWithBookLock(initial.getBookId(), () ->
                txTemplate.execute(status -> {
                    concurrencyCoordinator.lockBookRowInTransaction(initial.getBookId());

                    BookReservation reservation = reservationRepository.findById(reservationId)
                            .orElseThrow(() -> new ReservationException(
                                    HttpStatus.NOT_FOUND,
                                    "Reservation not found with id: " + reservationId
                            ));

                    if (!caller.isLibrarian() && !reservation.getUserId().equals(callerId)) {
                        throw new ReservationException(
                                HttpStatus.FORBIDDEN,
                                "You are not authorized to cancel another user's reservation"
                        );
                    }

                    if (reservation.getStatus() != ReservationStatus.WAITING
                            && reservation.getStatus() != ReservationStatus.READY_FOR_PICKUP) {
                        throw new ReservationException(
                                HttpStatus.CONFLICT,
                                "Reservation cannot be cancelled because its status is " + reservation.getStatus()
                        );
                    }

                    boolean wasReadyForPickup = reservation.getStatus() == ReservationStatus.READY_FOR_PICKUP;
                    reservation.setStatus(ReservationStatus.CANCELLED);
                    reservation.setQueuePosition(null);
                    BookReservation saved = reservationRepository.saveAndFlush(reservation);

                    if (wasReadyForPickup) {
                        boolean reassigned = promoteNextEligibleWaitingReservationInTx(reservation.getBookId(), null);
                        if (!reassigned) {
                            bookCatalogClient.incrementBookCopies(reservation.getBookId());
                        }
                    } else {
                        recalculateWaitingPositions(reservation.getBookId());
                    }

                    long waitingCount = reservationRepository.countByBookIdAndStatus(
                            reservation.getBookId(),
                            ReservationStatus.WAITING
                    );
                    log.info("Cancelled reservation {} for book {} (wasReadyForPickup={})",
                            saved.getReservationNumber(), saved.getBookId(), wasReadyForPickup);

                    return ReservationResponse.fromEntity(saved, null, waitingCount, true);
                })
        );
    }

    // =========================================================================
    // E. PICKUP RESERVED BOOK (Ownership enforced + Integrated with Loan issuance)
    // =========================================================================

    public ReservationPickupResponse pickupReservation(Long reservationId, UserPrincipal caller) {
        Long callerId = requireAuthenticatedUserId(caller);
        BookReservation initial = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ReservationException(
                        HttpStatus.NOT_FOUND,
                        "Reservation not found with id: " + reservationId
                ));

        // Only the assigned user can collect that reserved book
        if (!initial.getUserId().equals(callerId)) {
            throw new ReservationException(
                    HttpStatus.FORBIDDEN,
                    "Access denied: only the user assigned to this reservation can collect the book"
            );
        }

        // Verify book still exists in BookService
        BookSummaryDto book = bookCatalogClient.getBook(initial.getBookId());

        PickupAttemptResult result = concurrencyCoordinator.executeWithBookLock(initial.getBookId(), () ->
                txTemplate.execute(status -> {
                    concurrencyCoordinator.lockBookRowInTransaction(initial.getBookId());

                    BookReservation reservation = reservationRepository.findById(reservationId)
                            .orElseThrow(() -> new ReservationException(
                                    HttpStatus.NOT_FOUND,
                                    "Reservation not found with id: " + reservationId
                            ));

                    if (!reservation.getUserId().equals(callerId)) {
                        throw new ReservationException(
                                HttpStatus.FORBIDDEN,
                                "Access denied: only the user assigned to this reservation can collect the book"
                        );
                    }

                    if (reservation.getStatus() == ReservationStatus.EXPIRED) {
                        return PickupAttemptResult.expired("Reservation pickup window has expired");
                    }

                    if (reservation.getStatus() == ReservationStatus.CANCELLED) {
                        throw new ReservationException(HttpStatus.CONFLICT, "Reservation has been cancelled");
                    }

                    if (reservation.getStatus() == ReservationStatus.COMPLETED) {
                        throw new ReservationException(HttpStatus.CONFLICT, "Reservation has already been picked up");
                    }

                    if (reservation.getStatus() == ReservationStatus.WAITING) {
                        throw new ReservationException(
                                HttpStatus.CONFLICT,
                                "Book is not ready for pickup yet. Current queue position: #" + reservation.getQueuePosition()
                        );
                    }

                    // Check deadline expiry cleanly and commit expiration + next assignment if past deadline
                    if (reservation.getExpiryDate() != null && LocalDateTime.now().isAfter(reservation.getExpiryDate())) {
                        expireSingleReservationInTx(reservation);
                        return PickupAttemptResult.expired(
                                "Reservation pickup window expired on " + reservation.getExpiryDate()
                        );
                    }

                    // Existing borrowing restriction check
                    if (loanRepository.existsByUserIdAndBookIdAndStatus(callerId, reservation.getBookId(), "BORROWED")) {
                        throw new ReservationException(
                                HttpStatus.CONFLICT,
                                "User already has an active loan for this book"
                        );
                    }

                    Loan loan = new Loan();
                    loan.setUserId(callerId);
                    loan.setBookId(reservation.getBookId());
                    loan.setIssueDate(LocalDate.now());
                    loan.setReturnDate(null);
                    loan.setStatus("BORROWED");
                    loan.setFineAmount(null);
                    Loan savedLoan = loanRepository.save(loan);

                    reservation.setStatus(ReservationStatus.COMPLETED);
                    reservation.setQueuePosition(null);
                    reservation.setCompletedLoanId(savedLoan.getLoanId());
                    BookReservation savedReservation = reservationRepository.saveAndFlush(reservation);

                    recalculateWaitingPositions(reservation.getBookId());
                    long waitingCount = reservationRepository.countByBookIdAndStatus(
                            reservation.getBookId(),
                            ReservationStatus.WAITING
                    );

                    ReservationResponse resDto = ReservationResponse.fromEntity(savedReservation, book, waitingCount, true);
                    return PickupAttemptResult.success(
                            new ReservationPickupResponse(
                                    "Reserved book picked up successfully and loan #" + savedLoan.getLoanId() + " created",
                                    resDto,
                                    savedLoan
                            )
                    );
                })
        );

        if (result != null && result.expiredMessage != null) {
            throw new ReservationException(HttpStatus.GONE, result.expiredMessage);
        }
        return result != null ? result.pickupResponse : null;
    }

    // =========================================================================
    // F. RESERVATION EXPIRY SWEEP (Scheduled + On-demand + Admin)
    // =========================================================================

    public int processExpiredReservations() {
        List<BookReservation> expired = reservationRepository.findByStatusAndExpiryDateBefore(
                ReservationStatus.READY_FOR_PICKUP,
                LocalDateTime.now()
        );
        int processedCount = 0;
        for (BookReservation candidate : expired) {
            boolean processed = concurrencyCoordinator.executeWithBookLock(candidate.getBookId(), () ->
                    Boolean.TRUE.equals(txTemplate.execute(status -> {
                        concurrencyCoordinator.lockBookRowInTransaction(candidate.getBookId());
                        BookReservation fresh = reservationRepository.findById(candidate.getId()).orElse(null);
                        if (fresh == null
                                || fresh.getStatus() != ReservationStatus.READY_FOR_PICKUP
                                || fresh.getExpiryDate() == null
                                || !LocalDateTime.now().isAfter(fresh.getExpiryDate())) {
                            return false;
                        }
                        expireSingleReservationInTx(fresh);
                        return true;
                    }))
            );
            if (processed) {
                processedCount++;
            }
        }
        if (processedCount > 0) {
            log.info("Processed {} expired reservation(s) and updated queues.", processedCount);
        }
        return processedCount;
    }

    public int processExpiredReservationsForBook(Long bookId) {
        List<BookReservation> expired = reservationRepository.findByBookIdAndStatusAndExpiryDateBefore(
                bookId,
                ReservationStatus.READY_FOR_PICKUP,
                LocalDateTime.now()
        );
        if (expired.isEmpty()) {
            return 0;
        }
        return concurrencyCoordinator.executeWithBookLock(bookId, () ->
                txTemplate.execute(status -> {
                    concurrencyCoordinator.lockBookRowInTransaction(bookId);
                    List<BookReservation> currentExpired = reservationRepository.findByBookIdAndStatusAndExpiryDateBefore(
                            bookId,
                            ReservationStatus.READY_FOR_PICKUP,
                            LocalDateTime.now()
                    );
                    int count = 0;
                    for (BookReservation fresh : currentExpired) {
                        expireSingleReservationInTx(fresh);
                        count++;
                    }
                    return count;
                })
        );
    }

    // =========================================================================
    // G. ADMIN ENDPOINTS (LIBRARIAN ONLY)
    // =========================================================================

    public ReservationAdminSummaryResponse getAdminAllReservations(
            ReservationStatus statusFilter,
            Long bookIdFilter,
            String query
    ) {
        processExpiredReservations();

        List<BookReservation> all = reservationRepository.findAllByOrderByCreatedAtDescIdDesc();
        Map<Long, Long> waitingCounts = getWaitingSummaryMap();

        long waitingTotal = all.stream().filter(r -> r.getStatus() == ReservationStatus.WAITING).count();
        long readyTotal = all.stream().filter(r -> r.getStatus() == ReservationStatus.READY_FOR_PICKUP).count();
        long completedTotal = all.stream().filter(r -> r.getStatus() == ReservationStatus.COMPLETED).count();
        long cancelledTotal = all.stream().filter(r -> r.getStatus() == ReservationStatus.CANCELLED).count();
        long expiredTotal = all.stream().filter(r -> r.getStatus() == ReservationStatus.EXPIRED).count();

        String normalizedQuery = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";

        List<ReservationResponse> filtered = all.stream()
                .filter(r -> statusFilter == null || r.getStatus() == statusFilter)
                .filter(r -> bookIdFilter == null || bookIdFilter.equals(r.getBookId()))
                .filter(r -> normalizedQuery.isEmpty()
                        || (r.getReservationNumber() != null && r.getReservationNumber().toLowerCase(Locale.ROOT).contains(normalizedQuery))
                        || (r.getUsername() != null && r.getUsername().toLowerCase(Locale.ROOT).contains(normalizedQuery))
                        || (r.getBookTitle() != null && r.getBookTitle().toLowerCase(Locale.ROOT).contains(normalizedQuery))
                        || String.valueOf(r.getUserId()).contains(normalizedQuery)
                        || String.valueOf(r.getBookId()).contains(normalizedQuery))
                .map(r -> ReservationResponse.fromEntity(r, null, waitingCounts.getOrDefault(r.getBookId(), 0L), true))
                .toList();

        ReservationAdminSummaryResponse summary = new ReservationAdminSummaryResponse();
        summary.setTotal(all.size());
        summary.setWaiting(waitingTotal);
        summary.setReadyForPickup(readyTotal);
        summary.setCompleted(completedTotal);
        summary.setCancelled(cancelledTotal);
        summary.setExpired(expiredTotal);
        summary.setReservations(filtered);
        return summary;
    }

    public List<ReservationResponse> getAdminWaitingReservations() {
        processExpiredReservations();
        List<BookReservation> waitingList = reservationRepository.findAllWaitingOrdered();
        Map<Long, Long> waitingCounts = getWaitingSummaryMap();
        return waitingList.stream()
                .map(r -> ReservationResponse.fromEntity(r, null, waitingCounts.getOrDefault(r.getBookId(), 0L), true))
                .toList();
    }

    // =========================================================================
    // H. IN-APP NOTIFICATIONS
    // =========================================================================

    public List<ReservationNotificationResponse> getMyNotifications(UserPrincipal caller) {
        Long userId = requireAuthenticatedUserId(caller);
        return notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(ReservationNotificationResponse::fromEntity)
                .toList();
    }

    public ReservationNotificationResponse markNotificationAsRead(Long notificationId, UserPrincipal caller) {
        Long userId = requireAuthenticatedUserId(caller);
        ReservationNotification notif = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ReservationException(
                        HttpStatus.NOT_FOUND,
                        "Notification not found with id: " + notificationId
                ));

        if (!caller.isLibrarian() && !notif.getUserId().equals(userId)) {
            throw new ReservationException(
                    HttpStatus.FORBIDDEN,
                    "You are not authorized to update another user's notification"
            );
        }

        notif.setRead(true);
        ReservationNotification saved = notificationRepository.save(notif);

        reservationRepository.findById(notif.getReservationId()).ifPresent(res -> {
            if (res.getNotificationStatus() == NotificationStatus.SENT) {
                res.setNotificationStatus(NotificationStatus.READ);
                reservationRepository.save(res);
            }
        });

        return ReservationNotificationResponse.fromEntity(saved);
    }

    // =========================================================================
    // INTERNAL HELPERS
    // =========================================================================

    private boolean promoteNextEligibleWaitingReservationInTx(Long bookId, Long returnedLoanId) {
        List<BookReservation> waitingQueue = reservationRepository.findWaitingQueueByBookId(bookId);
        BookReservation eligibleCandidate = null;

        for (BookReservation candidate : waitingQueue) {
            if (!loanRepository.existsByUserIdAndBookIdAndStatus(candidate.getUserId(), bookId, "BORROWED")) {
                eligibleCandidate = candidate;
                break;
            }
        }

        if (eligibleCandidate == null) {
            recalculateWaitingPositions(bookId);
            return false;
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime deadline = computePickupDeadline(now);

        eligibleCandidate.setStatus(ReservationStatus.READY_FOR_PICKUP);
        eligibleCandidate.setQueuePosition(null);
        eligibleCandidate.setAssignedDate(now);
        eligibleCandidate.setExpiryDate(deadline);
        if (returnedLoanId != null) {
            eligibleCandidate.setAssignedLoanId(returnedLoanId);
        }

        if (eligibleCandidate.getNotificationStatus() == NotificationStatus.NONE) {
            eligibleCandidate.setNotificationStatus(NotificationStatus.SENT);
            createNotificationIdempotently(
                    eligibleCandidate,
                    "READY_FOR_PICKUP",
                    String.format("Good news! \"%s\" is now ready for pickup. Please collect before %s.",
                            eligibleCandidate.getBookTitle() != null ? eligibleCandidate.getBookTitle() : "Book #" + bookId,
                            deadline.format(DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm"))),
                    deadline
            );
        }

        reservationRepository.saveAndFlush(eligibleCandidate);
        recalculateWaitingPositions(bookId);

        log.info("Assigned book {} copy to reservation {} (user {}, priority {}, deadline {})",
                bookId, eligibleCandidate.getReservationNumber(), eligibleCandidate.getUserId(),
                eligibleCandidate.getPriority(), deadline);
        return true;
    }

    private void expireSingleReservationInTx(BookReservation reservation) {
        reservation.setStatus(ReservationStatus.EXPIRED);
        reservation.setQueuePosition(null);
        reservationRepository.saveAndFlush(reservation);

        createNotificationIdempotently(
                reservation,
                "EXPIRED",
                String.format("Your pickup window for \"%s\" expired and the copy was released to the queue.",
                        reservation.getBookTitle() != null ? reservation.getBookTitle() : "Book #" + reservation.getBookId()),
                reservation.getExpiryDate()
        );

        boolean reassigned = promoteNextEligibleWaitingReservationInTx(reservation.getBookId(), null);
        if (!reassigned) {
            bookCatalogClient.incrementBookCopies(reservation.getBookId());
        }
    }

    private void createNotificationIdempotently(
            BookReservation reservation,
            String notificationType,
            String message,
            LocalDateTime pickupDeadline
    ) {
        if (notificationRepository.existsByReservationIdAndNotificationType(reservation.getId(), notificationType)) {
            return;
        }
        ReservationNotification notification = new ReservationNotification();
        notification.setUserId(reservation.getUserId());
        notification.setReservationId(reservation.getId());
        notification.setBookId(reservation.getBookId());
        notification.setBookTitle(
                reservation.getBookTitle() != null ? reservation.getBookTitle() : "Book #" + reservation.getBookId()
        );
        notification.setNotificationType(notificationType);
        notification.setMessage(message);
        notification.setPickupDeadline(pickupDeadline);
        notification.setRead(false);
        notificationRepository.save(notification);
    }

    private void recalculateWaitingPositions(Long bookId) {
        List<BookReservation> waitingQueue = reservationRepository.findWaitingQueueByBookId(bookId);
        int position = 1;
        List<BookReservation> changed = new ArrayList<>();
        for (BookReservation r : waitingQueue) {
            if (r.getQueuePosition() == null || r.getQueuePosition() != position) {
                r.setQueuePosition(position);
                changed.add(r);
            }
            position++;
        }
        if (!changed.isEmpty()) {
            reservationRepository.saveAll(changed);
            reservationRepository.flush();
        }
    }

    private LocalDateTime computePickupDeadline(LocalDateTime from) {
        if (pickupExpiryMinutesOverride > 0) {
            return from.plusMinutes(pickupExpiryMinutesOverride);
        }
        long hours = pickupExpiryHours > 0 ? pickupExpiryHours : 48L;
        return from.plusHours(hours);
    }

    private ReservationPriority resolvePriority(String role) {
        if ("FACULTY".equalsIgnoreCase(role)) {
            return ReservationPriority.FACULTY;
        }
        return ReservationPriority.STUDENT;
    }

    private Long requireAuthenticatedUserId(UserPrincipal caller) {
        if (caller == null || caller.getUserId() == null) {
            throw new ReservationException(
                    HttpStatus.UNAUTHORIZED,
                    "Authenticated user ID claim missing in token; please sign in again"
            );
        }
        return caller.getUserId();
    }

    private String generateReservationNumber() {
        String datePart = LocalDate.now().format(RES_NUM_DATE);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
        return "RES-" + datePart + "-" + randomPart;
    }

    private static class PickupAttemptResult {
        final ReservationPickupResponse pickupResponse;
        final String expiredMessage;

        private PickupAttemptResult(ReservationPickupResponse pickupResponse, String expiredMessage) {
            this.pickupResponse = pickupResponse;
            this.expiredMessage = expiredMessage;
        }

        static PickupAttemptResult success(ReservationPickupResponse response) {
            return new PickupAttemptResult(response, null);
        }

        static PickupAttemptResult expired(String message) {
            return new PickupAttemptResult(null, message);
        }
    }
}
