package com.example.project_management_backend.feature.notification.repository;

import com.example.project_management_backend.feature.notification.entity.NotificationPreference;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, Long> {

    List<NotificationPreference> findByUserId(Long userId);

    List<NotificationPreference> findByTypeAndUserIdIn(NotificationType type, Collection<Long> userIds);

    @Query(value = "select task_reminder_days from notification_settings where user_id = :userId", nativeQuery = true)
    Optional<Integer> findReminderDays(@Param("userId") Long userId);

    @Modifying
    @Query(value = "insert into notification_settings (user_id, task_reminder_days) values (:userId, :days) "
            + "on conflict (user_id) do update set task_reminder_days = excluded.task_reminder_days",
            nativeQuery = true)
    void saveReminderDays(@Param("userId") Long userId, @Param("days") int days);
}
