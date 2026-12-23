package com.example.project_management_backend.feature.notification.service.impl;

import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.notification.dto.NotificationResponse;
import com.example.project_management_backend.feature.notification.entity.Notification;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.notification.repository.NotificationRepository;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final CurrentActorProvider currentActorProvider;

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

    private void notify(Actor actor, Task task, NotificationType type, Set<Long> userIds) {
        for (Long userId : userIds) {
            if (!userId.equals(actor.userId())) {
                notificationRepository.save(new Notification(userRepository.getReferenceById(userId), type, task,
                        userRepository.getReferenceById(actor.userId())));
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> listMine(boolean unreadOnly, int page, int size) {
        Actor actor = currentActorProvider.current();
        return PageResponse.from(notificationRepository
                .findMine(actor.userId(), ProjectAccess.canAccessAll(actor), unreadOnly, PageRequest.of(page, size))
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
        if (!notificationRepository.existsByIdAndUserId(id, currentActorProvider.current().userId())) {
            throw new NotFoundException("Notification " + id + " was not found");
        }
        notificationRepository.markRead(id, Instant.now());
    }

    @Override
    public int markAllRead() {
        return notificationRepository.markAllRead(currentActorProvider.current().userId(), Instant.now());
    }
}
