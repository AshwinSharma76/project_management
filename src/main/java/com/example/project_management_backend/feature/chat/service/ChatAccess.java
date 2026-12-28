package com.example.project_management_backend.feature.chat.service;

import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.chat.entity.ChatRoom;
import com.example.project_management_backend.feature.chat.enums.ChatType;
import com.example.project_management_backend.feature.chat.repository.ChatMemberRepository;
import com.example.project_management_backend.feature.chat.repository.ChatRoomRepository;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Who may do what in a chat. Direct chats and groups belong to their members alone, whatever permissions somebody has.
 * The room of a project belongs to its team and to those who can access every project.
 */
@Component
@RequiredArgsConstructor
public class ChatAccess {

    private final ChatRoomRepository roomRepository;
    private final ChatMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final ProjectAccess projectAccess;

    /**
     * @param fromId only later messages can be seen
     * @param groupAdmin manages the group
     * @param moderator can delete the messages of others
     * @param obstacle why the user cannot write; null when they can
     */
    public record Access(ChatRoom room, long fromId, boolean groupAdmin, boolean moderator, String obstacle) {

        public void requireWriting() {
            if (obstacle != null) {
                throw new ConflictException(obstacle);
            }
        }
    }

    /** For everything that changes the chat: nobody else can change it until the transaction ends. */
    public Access lock(Long roomId, Actor actor) {
        roomRepository.lock(roomId).orElseThrow(() -> notFound(roomId));
        return find(roomId, actor);
    }

    public Access find(Long roomId, Actor actor) {
        ChatRoom room = roomRepository.findById(roomId).orElseThrow(() -> notFound(roomId));
        if (room.getType() == ChatType.PROJECT) {
            return project(room, actor);
        }
        // Not even the existence of somebody else's chat is told
        ChatMemberRepository.Member member = memberRepository.find(roomId, actor.userId())
                .orElseThrow(() -> notFound(roomId));
        boolean partnerGone = room.getType() == ChatType.DIRECT && memberRepository.findAll(roomId).stream()
                .filter(m -> !m.userId().equals(actor.userId()))
                .anyMatch(m -> !userRepository.findWithRoleById(m.userId()).orElseThrow().canSignIn());
        return new Access(room, member.fromId(), member.admin(), false,
                partnerGone ? "This user is not active any more" : null);
    }

    private Access project(ChatRoom room, Actor actor) {
        actor.requirePermission(PermissionCode.PROJECT_VIEW);
        Project project = projectAccess.findVisible(room.getProject().getId(), actor);
        boolean manages = ProjectAccess.canManage(project, actor);
        String obstacle = project.isArchived() ? "Project is archived. Restore it before writing."
                : !manages && projectAccess.roleOf(project, actor.userId()) == ProjectRole.VIEWER
                        ? "Viewers of a project can only read" : null;
        return new Access(room, 0, false, manages && !project.isArchived(), obstacle);
    }

    /** @return the event with everybody in the chat as audience */
    public LiveEvent toMembers(LiveEvent event, ChatRoom room) {
        return room.getType() == ChatType.PROJECT ? event.toProject(room.getProject().getId())
                : event.toUsers(memberRepository.findAll(room.getId()).stream()
                        .map(ChatMemberRepository.Member::userId).toArray(Long[]::new));
    }

    private static NotFoundException notFound(Long roomId) {
        return new NotFoundException("Chat " + roomId + " was not found");
    }
}
