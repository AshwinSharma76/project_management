package com.example.project_management_backend.feature.notification.repository;

import com.example.project_management_backend.feature.notification.entity.Notification;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** Leaves out projects the user can no longer open, and their chats. Many have no task, reminders no actor. */
    String MINE = "from Notification n left join n.task t left join t.project p left join n.actor x "
            + "left join n.chatRoom r left join r.project rp "
            + "where n.user.id = :userId "
            + "and (t.id is null or :viewAll = true or p.owner.id = :userId "
            + "or exists (select m.id from ProjectMember m where m.project = p and m.user.id = :userId)) "
            + "and (rp.id is null or :viewAll = true or rp.owner.id = :userId "
            + "or exists (select m.id from ProjectMember m where m.project = rp and m.user.id = :userId)) ";

    @EntityGraph(attributePaths = {"actor", "task", "task.project", "task.assignee", "leaveRequest",
            "leaveRequest.leaveType", "attendanceCorrection", "chatRoom", "chatRoom.project", "chatMessage"})
    @Query("select n " + MINE + "and (:unreadOnly = false or n.readAt is null) and (:type is null or n.type = :type) "
            + "and (lower(x.fullName) like :pattern escape '!' or lower(t.title) like :pattern escape '!' "
            + "or lower(p.name) like :pattern escape '!' or lower(r.name) like :pattern escape '!' "
            + "or lower(rp.name) like :pattern escape '!')")
    Page<Notification> findMine(@Param("userId") Long userId, @Param("viewAll") boolean viewAll,
            @Param("unreadOnly") boolean unreadOnly, @Param("type") NotificationType type,
            @Param("pattern") String pattern, Pageable pageable);

    @Query("select count(n) " + MINE + "and n.readAt is null")
    long countUnread(@Param("userId") Long userId, @Param("viewAll") boolean viewAll);

    boolean existsByIdAndUserId(Long id, Long userId);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.id = :id and n.readAt is null")
    int markRead(@Param("id") Long id, @Param("now") Instant now);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.user.id = :userId and n.readAt is null")
    int markAllRead(@Param("userId") Long userId, @Param("now") Instant now);

    /** Team members who are assigned to the task or have commented on it. */
    @Query("select m.user.id from ProjectMember m where m.project.id = :projectId and (m.user.id = :assigneeId "
            + "or exists (select c.id from TaskComment c where c.task.id = :taskId and c.author = m.user "
            + "and c.deletedAt is null))")
    List<Long> findInvolvedMembers(@Param("projectId") Long projectId, @Param("taskId") Long taskId,
            @Param("assigneeId") Long assigneeId);
}
