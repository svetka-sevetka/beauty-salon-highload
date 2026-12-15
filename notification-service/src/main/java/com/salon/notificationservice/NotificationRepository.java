package com.salon.notificationservice;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationRepository extends JpaRepository<NotificationEntity, Long> {
    boolean existsByEventId(String eventId);
    List<NotificationEntity> findAllByOrderByIdDesc();
}