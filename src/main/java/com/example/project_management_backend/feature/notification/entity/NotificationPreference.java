package com.example.project_management_backend.feature.notification.entity;

import com.example.project_management_backend.feature.notification.enums.NotificationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** How one user wants to hear about one type. Without a row the usual channels apply. */
@Entity
@Table(name = "notification_preferences")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationPreference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 40)
    private NotificationType type;

    @Column(nullable = false)
    private boolean inApp;

    @Column(nullable = false)
    private boolean email;

    public NotificationPreference(Long userId, NotificationType type) {
        this.userId = userId;
        this.type = type;
    }

    public void change(boolean inApp, boolean email) {
        this.inApp = inApp;
        this.email = email;
    }
}
