package com.example.project_management_backend.feature.notification.repository;

import com.example.project_management_backend.feature.notification.entity.NotificationPreference;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, Long> {

    List<NotificationPreference> findByUserId(Long userId);

    List<NotificationPreference> findByTypeAndUserIdIn(NotificationType type, Collection<Long> userIds);
}
