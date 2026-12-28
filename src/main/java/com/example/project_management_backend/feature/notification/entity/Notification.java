package com.example.project_management_backend.feature.notification.entity;

import com.example.project_management_backend.feature.attendance.entity.AttendanceCorrection;
import com.example.project_management_backend.feature.chat.entity.ChatMessage;
import com.example.project_management_backend.feature.chat.entity.ChatRoom;
import com.example.project_management_backend.feature.comment.entity.TaskComment;
import com.example.project_management_backend.feature.leave.entity.LeaveRequest;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Who is told. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private NotificationType type;

    /** Exactly one of task, leaveRequest, attendanceCorrection and chatMessage is set. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "task_id")
    private Task task;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "leave_request_id")
    private LeaveRequest leaveRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attendance_correction_id")
    private AttendanceCorrection attendanceCorrection;

    /** Set together with its chat; written by ChatNotificationRepository. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chat_message_id")
    private ChatMessage chatMessage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chat_room_id")
    private ChatRoom chatRoom;

    /** Next to the task, for everything about comments. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "comment_id")
    private TaskComment comment;

    /** Who caused it; null for reminders. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    private User actor;

    private Instant readAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public Notification(User user, NotificationType type, LeaveRequest leaveRequest, User actor) {
        this.user = user;
        this.type = type;
        this.leaveRequest = leaveRequest;
        this.actor = actor;
    }

    public Notification(User user, NotificationType type, AttendanceCorrection correction, User actor) {
        this.user = user;
        this.type = type;
        this.attendanceCorrection = correction;
        this.actor = actor;
    }

    public Notification(User user, NotificationType type, TaskComment comment) {
        this(user, type, comment.getTask(), comment.getAuthor());
        this.comment = comment;
    }

    /** @param actor null for a reminder */
    public Notification(User user, NotificationType type, Task task, User actor) {
        this.user = user;
        this.type = type;
        this.task = task;
        this.actor = actor;
    }
}
