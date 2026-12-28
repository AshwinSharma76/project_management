package com.example.project_management_backend.feature.notification.dto;

import com.example.project_management_backend.feature.attendance.entity.AttendanceCorrection;
import com.example.project_management_backend.feature.attendance.enums.CorrectionStatus;
import com.example.project_management_backend.feature.chat.entity.ChatMessage;
import com.example.project_management_backend.feature.chat.entity.ChatRoom;
import com.example.project_management_backend.feature.chat.enums.ChatType;
import com.example.project_management_backend.feature.leave.entity.LeaveRequest;
import com.example.project_management_backend.feature.leave.enums.LeaveStatus;
import com.example.project_management_backend.feature.notification.entity.Notification;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Exactly one of task, leave, correction and chat is set.
 *
 * @param actor who caused it; null for a reminder
 * @param project of the task
 * @param commentId for everything about comments
 */
public record NotificationResponse(Long id, NotificationType type, UserSummary actor, TaskSummary task,
        ProjectSummary project, Long commentId, LeaveSummary leave, CorrectionSummary correction,
        ChatSummary chat, boolean read, Instant createdAt) {

    public record TaskSummary(Long id, String title, LocalDate dueDate, UserSummary assignee) {
    }

    public record ProjectSummary(Long id, String name) {
    }

    public record LeaveSummary(Long id, String leaveType, LocalDate startDate, LocalDate endDate, LeaveStatus status) {
    }

    public record CorrectionSummary(Long id, LocalDate date, CorrectionStatus status) {
    }

    /**
     * @param name of the group or project; null for DIRECT, where it is the actor
     * @param text the beginning of the message
     */
    public record ChatSummary(Long id, ChatType type, String name, Long messageId, String text) {

        static ChatSummary of(ChatRoom room, ChatMessage message) {
            return room == null ? null : new ChatSummary(room.getId(), room.getType(), room.title(),
                    message.getId(), message.preview());
        }
    }

    public static NotificationResponse from(Notification n) {
        Task task = n.getTask();
        LeaveRequest leave = n.getLeaveRequest();
        AttendanceCorrection correction = n.getAttendanceCorrection();
        return new NotificationResponse(n.getId(), n.getType(), UserSummary.from(n.getActor()),
                task == null ? null : new TaskSummary(task.getId(), task.getTitle(), task.getDueDate(),
                        UserSummary.from(task.getAssignee())),
                task == null ? null : new ProjectSummary(task.getProject().getId(), task.getProject().getName()),
                n.getComment() == null ? null : n.getComment().getId(),
                leave == null ? null : new LeaveSummary(leave.getId(), leave.getLeaveType().getName(),
                        leave.getStartDate(), leave.getEndDate(), leave.getStatus()),
                correction == null ? null : new CorrectionSummary(correction.getId(), correction.getWorkDate(),
                        correction.getStatus()),
                ChatSummary.of(n.getChatRoom(), n.getChatMessage()),
                n.getReadAt() != null, n.getCreatedAt());
    }
}
