package com.klu.controller;

import com.klu.dto.BookQueueResponse;
import com.klu.dto.ReservationAdminSummaryResponse;
import com.klu.dto.ReservationNotificationResponse;
import com.klu.dto.ReservationPickupResponse;
import com.klu.dto.ReservationResponse;
import com.klu.entity.ReservationStatus;
import com.klu.exception.ReservationException;
import com.klu.security.UserPrincipal;
import com.klu.service.ReservationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/reservations")
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping("/{bookId}")
    public ResponseEntity<ReservationResponse> createReservation(
            @PathVariable Long bookId,
            Authentication authentication
    ) {
        UserPrincipal caller = extractPrincipal(authentication);
        ReservationResponse created = reservationService.createReservation(bookId, caller);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/my")
    public List<ReservationResponse> getMyReservations(Authentication authentication) {
        UserPrincipal caller = extractPrincipal(authentication);
        return reservationService.getMyReservations(caller);
    }

    @GetMapping("/summary")
    public Map<Long, Long> getWaitingSummary() {
        return reservationService.getWaitingSummaryMap();
    }

    @GetMapping("/book/{bookId}/queue")
    public BookQueueResponse getBookQueue(
            @PathVariable Long bookId,
            Authentication authentication
    ) {
        UserPrincipal caller = authentication != null && authentication.getPrincipal() instanceof UserPrincipal up
                ? up
                : null;
        return reservationService.getBookQueue(bookId, caller);
    }

    @GetMapping("/notifications/my")
    public List<ReservationNotificationResponse> getMyNotifications(Authentication authentication) {
        UserPrincipal caller = extractPrincipal(authentication);
        return reservationService.getMyNotifications(caller);
    }

    @PutMapping("/notifications/{notificationId}/read")
    public ReservationNotificationResponse markNotificationAsRead(
            @PathVariable Long notificationId,
            Authentication authentication
    ) {
        UserPrincipal caller = extractPrincipal(authentication);
        return reservationService.markNotificationAsRead(notificationId, caller);
    }

    @GetMapping("/admin/all")
    public ReservationAdminSummaryResponse getAdminAllReservations(
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(required = false) Long bookId,
            @RequestParam(required = false) String query
    ) {
        return reservationService.getAdminAllReservations(status, bookId, query);
    }

    @GetMapping("/admin/waiting")
    public List<ReservationResponse> getAdminWaitingReservations() {
        return reservationService.getAdminWaitingReservations();
    }

    @PostMapping("/admin/process-expired")
    public ResponseEntity<Map<String, Object>> triggerExpirySweep() {
        int processedCount = reservationService.processExpiredReservations();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("processedExpiredCount", processedCount);
        body.put("message", "Processed " + processedCount + " expired reservation(s)");
        return ResponseEntity.ok(body);
    }

    @GetMapping("/{reservationId}")
    public ReservationResponse getReservationById(
            @PathVariable Long reservationId,
            Authentication authentication
    ) {
        UserPrincipal caller = extractPrincipal(authentication);
        return reservationService.getReservationById(reservationId, caller);
    }

    @DeleteMapping("/{reservationId}")
    public ReservationResponse cancelReservation(
            @PathVariable Long reservationId,
            Authentication authentication
    ) {
        UserPrincipal caller = extractPrincipal(authentication);
        return reservationService.cancelReservation(reservationId, caller);
    }

    @PostMapping("/{reservationId}/pickup")
    public ReservationPickupResponse pickupReservation(
            @PathVariable Long reservationId,
            Authentication authentication
    ) {
        UserPrincipal caller = extractPrincipal(authentication);
        return reservationService.pickupReservation(reservationId, caller);
    }

    private UserPrincipal extractPrincipal(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal;
        }
        throw new ReservationException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
}
