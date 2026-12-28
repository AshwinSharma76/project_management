package com.example.project_management_backend.feature.chat.service.impl;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.chat.dto.ChatMemberResponse;
import com.example.project_management_backend.feature.chat.dto.ChatResponse;
import com.example.project_management_backend.feature.chat.dto.ChatUnreadResponse;
import com.example.project_management_backend.feature.chat.dto.ChatUserResponse;
import com.example.project_management_backend.feature.chat.entity.ChatRoom;
import com.example.project_management_backend.feature.chat.enums.ChatType;
import com.example.project_management_backend.feature.chat.repository.ChatListRepository;
import com.example.project_management_backend.feature.chat.repository.ChatMemberRepository;
import com.example.project_management_backend.feature.chat.repository.ChatRoomRepository;
import com.example.project_management_backend.feature.chat.service.ChatAccess;
import com.example.project_management_backend.feature.chat.service.ChatService;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.dto.Presence;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.live.service.LivePresence;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.project.service.ProjectAccess;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ChatServiceImpl implements ChatService {

    private final ChatRoomRepository roomRepository;
    private final ChatMemberRepository memberRepository;
    private final ChatListRepository listRepository;
    private final UserRepository userRepository;
    private final LivePresence livePresence;
    private final ChatAccess chatAccess;
    private final ProjectAccess projectAccess;
    private final NotificationService notificationService;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ChatResponse> list(ChatType type, ListQuery query) {
        return listRepository.find(currentActorProvider.current(), type, query);
    }

    @Override
    @Transactional(readOnly = true)
    public ChatResponse get(Long id) {
        return find(id, currentActorProvider.current());
    }

    private ChatResponse find(Long id, Actor actor) {
        return listRepository.findOne(actor, id)
                .orElseThrow(() -> new NotFoundException("Chat " + id + " was not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public ChatUnreadResponse countUnread() {
        return listRepository.countUnread(currentActorProvider.current());
    }

    @Override
    public ChatResponse openDirect(Long userId) {
        Actor actor = currentActorProvider.current();
        if (userId.equals(actor.userId())) {
            throw new BadRequestException("You cannot chat with yourself");
        }
        String key = Math.min(userId, actor.userId()) + ":" + Math.max(userId, actor.userId());
        Long id = roomRepository.findIdOfDirect(key);
        if (id == null) {
            userRepository.findWithRoleById(userId).filter(u -> u.canSignIn() && !u.getRole().isAdministrator())
                    .orElseThrow(() -> new NotFoundException("User " + userId + " was not found"));
            // When both open it at the same moment, the second one gets the chat of the first
            roomRepository.addDirect(key);
            id = roomRepository.findIdOfDirect(key);
            memberRepository.add(id, Math.min(userId, actor.userId()), false, 0);
            memberRepository.add(id, Math.max(userId, actor.userId()), false, 0);
            log.info("Direct chat created: id={}, userId={}, byUserId={}", id, userId, actor.userId());
        }
        return find(id, actor);
    }

    @Override
    public ChatResponse openProject(Long projectId) {
        Actor actor = currentActorProvider.current();
        actor.requirePermission(PermissionCode.PROJECT_VIEW);
        projectAccess.findVisible(projectId, actor);
        Long id = roomRepository.findIdOfProject(projectId).orElseGet(() -> {
            roomRepository.addForProject(projectId);
            return roomRepository.findIdOfProject(projectId).orElseThrow();
        });
        return find(id, actor);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ChatUserResponse> users(ListQuery query) {
        Page<User> page = userRepository.findChatPartners(currentActorProvider.current().userId(), query.pattern(),
                PageRequest.of(query.page(), query.size()));
        Map<Long, Presence> presence = livePresence.of(page.map(User::getId).getContent());
        return PageResponse.from(page.map(u -> new ChatUserResponse(u.getId(), u.getFullName(), u.getUsername(),
                presence.get(u.getId()).online(), presence.get(u.getId()).lastSeenAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Presence> presence(Set<Long> userIds) {
        List<Long> visible = userRepository.findWithRoleByIdIn(userIds).stream()
                .filter(u -> !u.getRole().isAdministrator()).map(User::getId).sorted().toList();
        Map<Long, Presence> presence = livePresence.of(visible);
        return visible.stream().map(presence::get).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ChatMemberResponse> members(Long id, ListQuery query) {
        ChatRoom room = chatAccess.find(id, currentActorProvider.current()).room();
        PageRequest wanted = PageRequest.of(query.page(), query.size());
        Set<Long> admins;
        Page<User> page;
        if (room.getType() == ChatType.PROJECT) {
            admins = Set.of(room.getProject().getOwner().getId());
            page = userRepository.findTeam(room.getProject().getId(), query.pattern(), wanted);
        } else {
            List<ChatMemberRepository.Member> members = memberRepository.findAll(id);
            admins = members.stream().filter(ChatMemberRepository.Member::admin)
                    .map(ChatMemberRepository.Member::userId).collect(Collectors.toSet());
            page = userRepository.findNamed(members.stream().map(ChatMemberRepository.Member::userId).toList(),
                    query.pattern(), wanted);
        }
        Map<Long, Presence> presence = livePresence.of(page.map(User::getId).getContent());
        return PageResponse.from(page.map(u -> {
            // Nobody is told when the administrator is there
            Presence p = u.getRole().isAdministrator() ? new Presence(u.getId(), false, null)
                    : presence.get(u.getId());
            return new ChatMemberResponse(UserSummary.from(u), admins.contains(u.getId()), p.online(),
                    p.lastSeenAt());
        }));
    }

    @Override
    public void markRead(Long id, Long messageId) {
        Actor actor = currentActorProvider.current();
        ChatRoom room = chatAccess.find(id, actor).room();
        // Not further than the newest message, or later ones would never be unread
        long read = Math.min(messageId, room.getLastMessageId());
        boolean changed = read > 0 && (room.getType() == ChatType.PROJECT
                ? memberRepository.markProjectRead(id, actor.userId(), read)
                : memberRepository.markRead(id, actor.userId(), read));
        notificationService.chatRead(actor.userId(), id, read);
        if (changed) {
            // The other tabs of this user
            livePublisher.publish(LiveEvent.of(LiveResource.CHAT, id).toUsers(actor.userId()));
        }
    }
}
