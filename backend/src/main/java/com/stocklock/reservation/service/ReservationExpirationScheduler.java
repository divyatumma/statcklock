package com.stocklock.reservation.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReservationExpirationScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpirationScheduler.class);

    private final ReservationService reservationService;

    public ReservationExpirationScheduler(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @Scheduled(cron = "${stocklock.reservation.expiration-cron}")
    public void expireReservations() {
        int expired = reservationService.expireExpiredReservations();
        if (expired > 0) {
            log.info("Expired {} reservation(s)", expired);
        }
    }
}
