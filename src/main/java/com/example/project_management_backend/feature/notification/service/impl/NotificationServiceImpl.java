package com.example.project_management_backend.feature.notification.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.util.SortFields;
import com.example.project_management_backend.feature.leave.entity.LeaveRequest;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.notification.dto.NotificationResponse;
import com.example.project_management_backend.feature.notification.entity.Notification;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.notification.repository.NotificationRepository;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationServiceImpl implements NotificationService {

    private static final SortFields SORT = new SortFields("createdAt,desc", "n.id")
            .value("createdAt", "n.createdAt").text("actor", "n.actor.fullName");

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void taskAssigned(Actor actor, Task task) {
        notify(actor, task, NotificationType.TASK_ASSIGNED, Set.of(task.getAssignee().getId()));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void commentAdded(Actor actor, Task task) {
        Project project = task.getProject();
        Long assigneeId = task.getAssignee() == null ? null : task.getAssignee().getId();
        Set<Long> userIds = new LinkedHashSet<>(
                notificationRepository.findInvolvedMembers(project.getId(), task.getId(), assigneeId));
        userIds.add(project.getOwner().getId());
        notify(actor, task, NotificationType.COMMENT_ADDED, userIds);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void leaveChanged(User actor, LeaveRequest leave, NotificationType type, List<User> receivers) {
        for (User receiver : receivers) {
            if (!receiver.getId().equals(actor.getId())) {
                notificationRepository.save(new Notification(receiver, type, leave, actor));
                tell(receiver.getId());
            }
        }
    }

    private void notify(Actor actor, Task task, NotificationType type, Set<Long> userIds) {
        for (Long userId : userIds) {
            if (!userId.equals(actor.userId())) {
                notificationRepository.save(new Notification(userRepository.getReferenceById(userId), type, task,
                        userRepository.getReferenceById(actor.userId())));
                tell(userId);
            }
        }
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
        livePublisher.publish(LiveEvent.of(LiveResource.NOTIFICATION, null).toUsers(userId));
    }
}
