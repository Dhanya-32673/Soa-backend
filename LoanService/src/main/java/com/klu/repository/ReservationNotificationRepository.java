package com.klu.repository;

import com.klu.entity.ReservationNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReservationNotificationRepository extends JpaRepository<ReservationNotification, Long> {

    List<ReservationNotification> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    boolean existsByReservationIdAndNotificationType(Long reservationId, String notificationType);

    long countByUserIdAndReadFalse(Long userId);
}
