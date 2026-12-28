package com.example.project_management_backend.feature.notification.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.mail.EmailDispatcher;
import com.example.project_management_backend.common.mail.EmailOutbox;
import com.example.project_management_backend.common.mail.MailService;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.attendance.entity.AttendanceCorrection;
import com.example.project_management_backend.feature.chat.entity.ChatMessage;
import com.example.project_management_backend.feature.chat.entity.ChatRoom;
import com.example.project_management_backend.feature.comment.entity.TaskComment;
import com.example.project_management_backend.feature.leave.entity.LeaveRequest;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.notification.dto.ChannelPreference;
import com.example.project_management_backend.feature.notification.dto.NotificationResponse;
import com.example.project_management_backend.feature.notification.entity.Notification;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.notification.repository.ChatNotificationRepository;
import com.example.project_management_backend.feature.notification.repository.NotificationRepository;
import com.example.project_management_backend.feature.notification.service.NotificationPreferenceService;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationServiceImpl implements NotificationService {

    private static final SortFields SORT = new SortFields("createdAt,desc", "n.id")
            .value("createdAt", "n.createdAt").text("actor", "x.fullName");
    private static final int MAX_SUBJECT = 200;
    /** For the tasks in an email; the outbox takes 5000 characters in all. */
    private static final int MAX_LIST = 4000;
    /** Of one live event; a notification of the database holds 8000 bytes. */
    private static final int MAX_RECEIVERS = 500;
    private static final String FOOTER =
            "\n\nYou can choose which emails you get in your notification settings.\n";

    private final NotificationRepository notificationRepository;
    private final ChatNotificationRepository chatNotificationRepository;
    private final UserRepository userRepository;
    private final ProjectMemberRepository memberRepository;
    private final NotificationPreferenceService preferenceService;
    private final MailService mailService;
    private final EmailOutbox emailOutbox;
    private final EmailDispatcher emailDispatcher;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void taskAssigned(Actor actor, Task task) {
        User by = userRepository.findById(actor.userId()).orElseThrow();
        deliver(List.of(task.getAssignee()), by, NotificationType.TASK_ASSIGNED,
                user -> new Notification(user, NotificationType.TASK_ASSIGNED, task, by),
                by.getFullName() + " assigned you a task: " + task.getTitle(), describe(task));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void tasksHandedOver(Actor actor, User assignee, List<Task> tasks) {
        User by = userRepository.findById(actor.userId()).orElseThrow();
        deliverAll(List.of(assignee), by, NotificationType.TASK_ASSIGNED,
                user -> tasks.stream().map(t -> new Notification(user, NotificationType.TASK_ASSIGNED, t, by)).toList(),
                by.getFullName() + " handed over tasks to you: " + tasks.size(),
                list(tasks, t -> t.getTitle() + " (" + t.getProject().getName() + ")"));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void tasksDueSoon(List<Task> tasks) {
        for (Task task : tasks) {
            deliver(List.of(task.getAssignee()), null, NotificationType.TASK_DUE_SOON,
                    user -> new Notification(user, NotificationType.TASK_DUE_SOON, task, null),
                    "Due on " + task.getDueDate() + ": " + task.getTitle(), describe(task));
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void tasksOverdue(List<Task> tasks) {
        Map<Long, User> managers = userRepository.findWithRoleByIdIn(tasks.stream()
                        .map(t -> t.getAssignee().getManager()).filter(Objects::nonNull).map(User::getId).distinct()
                        .toList()).stream().collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, List<Task>> own = new LinkedHashMap<>();
        Map<Long, List<Task>> team = new LinkedHashMap<>();
        Map<Long, User> receivers = new HashMap<>();
        for (Task task : tasks) {
            User assignee = task.getAssignee();
            receivers.put(assignee.getId(), assignee);
            own.computeIfAbsent(assignee.getId(), id -> new ArrayList<>()).add(task);
            User manager = assignee.getManager() == null ? null : managers.get(assignee.getManager().getId());
            User responsible = manager != null && canOpen(manager, task) ? manager : task.getProject().getOwner();
            if (!responsible.getId().equals(assignee.getId())) {
                receivers.put(responsible.getId(), responsible);
                team.computeIfAbsent(responsible.getId(), id -> new ArrayList<>()).add(task);
            }
        }
        own.forEach((id, late) -> overdue(receivers.get(id), late, NotificationType.TASK_OVERDUE, "Your task is late: ",
                "Your tasks are late: "));
        team.forEach((id, late) -> overdue(receivers.get(id), late, NotificationType.TEAM_TASK_OVERDUE,
                "A task of your team is late: ", "Tasks of your team are late: "));
    }

    private void overdue(User receiver, List<Task> tasks, NotificationType type, String one, String several) {
        deliverAll(List.of(receiver), null, type,
                user -> tasks.stream().map(t -> new Notification(user, type, t, null)).toList(),
                tasks.size() == 1 ? one + tasks.get(0).getTitle() : several + tasks.size(),
                list(tasks, t -> t.getTitle() + " (" + t.getProject().getName() + "), due " + t.getDueDate()
                        + (type == NotificationType.TASK_OVERDUE ? "" : ", " + t.getAssignee().getFullName())));
    }

    /** @param user with role and permissions */
    private boolean canOpen(User user, Task task) {
        if (!user.canSignIn()) {
            return false;
        }
        Actor actor = Actor.from(user);
        return actor.permissions().contains(PermissionCode.TASK_VIEW)
                && (ProjectAccess.canManage(task.getProject(), actor)
                        || memberRepository.existsByProjectIdAndUserId(task.getProject().getId(), user.getId()));
    }

    private static String list(List<Task> tasks, Function<Task, String> line) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < tasks.size(); i++) {
            String next = "- " + line.apply(tasks.get(i)) + "\n";
            if (text.length() + next.length() > MAX_LIST) {
                return text + "and " + (tasks.size() - i) + " more";
            }
            text.append(next);
        }
        return text.toString().stripTrailing();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void commentAdded(TaskComment comment, User repliedTo) {
        Task task = comment.getTask();
        Project project = task.getProject();
        Set<Long> others = new LinkedHashSet<>(notificationRepository.findInvolvedMembers(project.getId(),
                task.getId(), task.getAssignee() == null ? null : task.getAssignee().getId()));
        others.add(project.getOwner().getId());
        List<User> mentions = List.copyOf(comment.getMentions());
        mentioned(comment, mentions);
        mentions.forEach(u -> others.remove(u.getId()));
        // Whoever left the project meanwhile no longer hears of it
        if (repliedTo != null && !mentions.contains(repliedTo) && (others.remove(repliedTo.getId())
                || ProjectAccess.canAccessAll(Actor.from(repliedTo)))) {
            aboutComment(comment, NotificationType.COMMENT_REPLY, List.of(repliedTo), " answered your comment: ");
        }
        aboutComment(comment, NotificationType.COMMENT_ADDED, userRepository.findWithRoleByIdIn(others),
                " commented: ");
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void mentioned(TaskComment comment, List<User> users) {
        // Taking a mention out and putting it back tells nobody again
        aboutComment(comment, NotificationType.COMMENT_MENTION,
                users.stream().filter(comment::markTold).toList(), " mentioned you: ");
    }

    private void aboutComment(TaskComment comment, NotificationType type, List<User> receivers, String what) {
        deliver(receivers, comment.getAuthor(), type, user -> new Notification(user, type, comment),
                comment.getAuthor().getFullName() + what + comment.getTask().getTitle(),
                comment.getText() + "\n\n" + describe(comment.getTask()));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void leaveChanged(User actor, LeaveRequest leave, NotificationType type, List<User> receivers) {
        String who = type == NotificationType.LEAVE_REQUESTED ? " asked for leave" : " changed a leave request";
        deliver(receivers, actor, type, user -> new Notification(user, type, leave, actor),
                actor.getFullName() + who + ": " + leave.getStatus(),
                "Employee: " + leave.getUser().getFullName() + "\nLeave: " + leave.getLeaveType().getName() + ", "
                        + leave.getStartDate() + " to " + leave.getEndDate() + "\nStatus: " + leave.getStatus()
                        + note(leave.getDecisionNote()));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void correctionChanged(User actor, AttendanceCorrection correction, NotificationType type,
            List<User> receivers) {
        String who = type == NotificationType.CORRECTION_REQUESTED ? " asked for an attendance correction"
                : " decided on your attendance correction";
        deliver(receivers, actor, type, user -> new Notification(user, type, correction, actor),
                actor.getFullName() + who + ": " + correction.getStatus(),
                "Employee: " + correction.getUser().getFullName() + "\nDate: " + correction.getWorkDate()
                        + "\nReason: " + correction.getReason() + "\nStatus: " + correction.getStatus()
                        + note(correction.getDecisionNote()));
    }

    private static String note(String note) {
        return note == null ? "" : "\nNote: " + note;
    }

    private static String describe(Task task) {
        return "Task: " + task.getTitle() + "\nProject: " + task.getProject().getName()
                + (task.getDueDate() == null ? "" : "\nDue date: " + task.getDueDate());
    }

    /** @param actor null for a reminder; otherwise left out when among the receivers */
    private void deliver(List<User> receivers, User actor, NotificationType type,
            Function<User, Notification> notification, String subject, String text) {
        deliverAll(receivers, actor, type, user -> List.of(notification.apply(user)), subject, text);
    }

    private void deliverAll(List<User> receivers, User actor, NotificationType type,
            Function<User, List<Notification>> notifications, String subject, String text) {
        Map<Long, ChannelPreference> channels = receivers.isEmpty() ? Map.of()
                : preferenceService.channels(type, receivers.stream().map(User::getId).toList());
        boolean emails = false;
        for (User receiver : receivers) {
            ChannelPreference channel = channels.get(receiver.getId());
            if (actor != null && receiver.getId().equals(actor.getId())) {
                continue;
            }
            if (channel.inApp()) {
                notificationRepository.saveAll(notifications.apply(receiver));
                tell(receiver.getId());
            }
            emails |= channel.email() && queueEmail(receiver, subject, text);
        }
        if (emails) {
            emailDispatcher.sendAfterCommit();
        }
    }

    /** @return false when no email can be sent */
    private boolean queueEmail(User receiver, String subject, String text) {
        if (!receiver.canSignIn() || !mailService.isConfigured()) {
            return false;
        }
        String line = subject.replaceAll("\\p{Cntrl}+", " ");
        emailOutbox.add(receiver.getEmail(), line.substring(0, Math.min(line.length(), MAX_SUBJECT)),
                "Hello " + receiver.getFullName() + ",\n\n" + text + FOOTER);
        return true;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void chatMentioned(ChatMessage message, ChatRoom room, Set<Long> userIds) {
        User author = message.getAuthor();
        List<Long> receivers = userIds.stream().filter(id -> !id.equals(author.getId())).sorted().toList();
        if (receivers.isEmpty()) {
            return;
        }
        Map<Long, ChannelPreference> channels = preferenceService.channels(NotificationType.CHAT_MENTION, receivers);
        List<Long> inApp = receivers.stream().filter(id -> channels.get(id).inApp()).toList();
        if (!inApp.isEmpty()) {
            chatNotificationRepository.add(inApp, room.getId(), message.getId(), author.getId());
            tell(inApp);
        }
        List<Long> byEmail = receivers.stream().filter(id -> channels.get(id).email()).toList();
        if (byEmail.isEmpty()) {
            return;
        }
        // The message itself stays in the chat
        String where = room.title() == null ? "" : " in " + room.title();
        long queued = userRepository.findWithRoleByIdIn(byEmail).stream()
                .filter(u -> queueEmail(u, author.getFullName() + " mentioned you" + where,
                        author.getFullName() + " mentioned you in a chat" + (where.isEmpty() ? "" : ": " + room.title())
                                + ".\nOpen the chat to read the message."))
                .count();
        if (queued > 0) {
            emailDispatcher.sendAfterCommit();
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void chatRead(Long userId, Long roomId, long messageId) {
        tellIfAny(userId, chatNotificationRepository.removeUpTo(userId, roomId, messageId));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void chatMentionRemoved(Long userId, Long messageId) {
        tellIfAny(userId, chatNotificationRepository.remove(userId, messageId));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void chatMentionsRemoved(Long messageId, Set<Long> stillMentioned) {
        tell(chatNotificationRepository.removeExcept(messageId, stillMentioned));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> listMine(boolean unreadOnly, NotificationType type, ListQuery query) {
        Actor actor = currentActorProvider.current();
        return PageResponse.from(notificationRepository
                .findMine(actor.userId(), ProjectAccess.canAccessAll(actor), unreadOnly, type,
                        query.pattern(), query.pageable(SORT))
                .map(NotificationResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public long countUnread() {
        Actor actor = currentActorProvider.current();
        return notificationRepository.countUnread(actor.userId(), ProjectAccess.canAccessAll(actor));
    }

    @Override
    public void markRead(Long id) {
        Long userId = currentActorProvider.current().userId();
        if (!notificationRepository.existsByIdAndUserId(id, userId)) {
            throw new NotFoundException("Notification " + id + " was not found");
        }
        tellIfAny(userId, notificationRepository.markRead(id, Instant.now()));
    }

    @Override
    public int markAllRead() {
        Long userId = currentActorProvider.current().userId();
        int count = notificationRepository.markAllRead(userId, Instant.now());
        tellIfAny(userId, count);
        return count;
    }

    /** Silent without a change: a page that marks everything as read when it hears of news would never stop. */
    private void tellIfAny(Long userId, int count) {
        if (count > 0) {
            tell(userId);
        }
    }

    private void tell(Long userId) {
        tell(List.of(userId));
    }

    private void tell(List<Long> userIds) {
        for (int i = 0; i < userIds.size(); i += MAX_RECEIVERS) {
            livePublisher.publish(LiveEvent.of(LiveResource.NOTIFICATION, null).toUsers(
                    userIds.subList(i, Math.min(userIds.size(), i + MAX_RECEIVERS)).toArray(Long[]::new)));
        }
    }
}
