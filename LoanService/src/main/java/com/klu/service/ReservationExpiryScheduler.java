package com.klu.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReservationExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpiryScheduler.class);

    private final ReservationService reservationService;

    public ReservationExpiryScheduler(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @Scheduled(cron = "${reservation.expiry-check-cron:0 */5 * * * ?}")
    public void expireUncollectedReservations() {
        try {
            int expired = reservationService.processExpiredReservations();
            if (expired > 0) {
                log.info("Scheduled sweep expired {} uncollected pickup reservation(s)", expired);
            }
        } catch (Exception ex) {
            log.error("Error during scheduled reservation expiry check: {}", ex.getMessage(), ex);
        }
    }
}
