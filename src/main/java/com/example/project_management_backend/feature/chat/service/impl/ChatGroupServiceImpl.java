package com.example.project_management_backend.feature.chat.service.impl;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.chat.dto.ChatResponse;
import com.example.project_management_backend.feature.chat.dto.GroupRequest;
import com.example.project_management_backend.feature.chat.entity.ChatRoom;
import com.example.project_management_backend.feature.chat.enums.ChatType;
import com.example.project_management_backend.feature.chat.repository.ChatListRepository;
import com.example.project_management_backend.feature.chat.repository.ChatMemberRepository;
import com.example.project_management_backend.feature.chat.repository.ChatRoomRepository;
import com.example.project_management_backend.feature.chat.service.ChatAccess;
import com.example.project_management_backend.feature.chat.service.ChatGroupService;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ChatGroupServiceImpl implements ChatGroupService {

    private static final int MAX_MEMBERS = 200;

    private final ChatRoomRepository roomRepository;
    private final ChatMemberRepository memberRepository;
    private final ChatListRepository listRepository;
    private final UserRepository userRepository;
    private final ChatAccess chatAccess;
    private final NotificationService notificationService;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;

    @Override
    public ChatResponse create(GroupRequest request) {
        Actor actor = currentActorProvider.current();
        List<Long> others = usable(request.userIds(), actor);
        if (others.isEmpty()) {
            throw new BadRequestException("Choose at least one other person");
        }
        ChatRoom room = roomRepository.saveAndFlush(ChatRoom.group(request.name()));
        memberRepository.add(room.getId(), actor.userId(), true, 0);
        others.forEach(id -> memberRepository.add(room.getId(), id, false, 0));
        tellMembers(room);
        log.info("Chat group created: id={}, members={}, byUserId={}",
                room.getId(), others.size() + 1, actor.userId());
        return view(room, actor);
    }

    @Override
    public ChatResponse rename(Long id, String name) {
        Actor actor = currentActorProvider.current();
        ChatRoom room = managed(id, actor);
        room.rename(name);
        roomRepository.saveAndFlush(room);
        tellMembers(room);
        log.info("Chat group renamed: id={}, byUserId={}", id, actor.userId());
        return view(room, actor);
    }

    @Override
    public ChatResponse addMembers(Long id, Set<Long> userIds) {
        Actor actor = currentActorProvider.current();
        ChatRoom room = managed(id, actor);
        int added = 0;
        for (Long userId : usable(userIds, actor)) {
            if (memberRepository.add(id, userId, false, room.getLastMessageId())) {
                added++;
            }
        }
        if (memberRepository.findAll(id).size() > MAX_MEMBERS) {
            throw new ConflictException("A group can have at most " + MAX_MEMBERS + " members");
        }
        if (added > 0) {
            tellMembers(room);
        }
        log.info("Chat group members added: id={}, added={}, byUserId={}", id, added, actor.userId());
        return view(room, actor);
    }

    @Override
    public void removeMember(Long id, Long userId) {
        Actor actor = currentActorProvider.current();
        ChatRoom room = userId.equals(actor.userId()) ? group(id, actor).room() : managed(id, actor);
        LiveEvent event = event(room); // also for the one who goes
        if (!memberRepository.remove(id, userId)) {
            throw new NotFoundException("User " + userId + " is not in this group");
        }
        notificationService.chatRead(userId, id, Long.MAX_VALUE); // they cannot open these any more
        List<ChatMemberRepository.Member> left = memberRepository.findAll(id);
        if (left.isEmpty()) {
            roomRepository.remove(id);
        } else if (left.stream().noneMatch(ChatMemberRepository.Member::admin)) {
            Set<Long> active = userRepository.findWithRoleByIdIn(
                    left.stream().map(ChatMemberRepository.Member::userId).toList()).stream()
                    .filter(User::canSignIn).map(User::getId).collect(Collectors.toSet());
            Long next = left.stream().map(ChatMemberRepository.Member::userId).filter(active::contains).findFirst()
                    .orElse(left.get(0).userId());
            memberRepository.makeAdmin(id, next);
        }
        livePublisher.publish(event);
        log.info("Chat group member removed: id={}, userId={}, membersLeft={}, byUserId={}",
                id, userId, left.size(), actor.userId());
    }

    private ChatAccess.Access group(Long id, Actor actor) {
        ChatAccess.Access access = chatAccess.lock(id, actor);
        if (access.room().getType() != ChatType.GROUP) {
            throw new ConflictException("This is not a group");
        }
        return access;
    }

    private ChatRoom managed(Long id, Actor actor) {
        ChatAccess.Access access = group(id, actor);
        if (!access.groupAdmin()) {
            throw new AccessDeniedException("Only the administrator of the group can do this");
        }
        return access.room();
    }

    /** In the order of their ids and without the actor. */
    private List<Long> usable(Set<Long> userIds, Actor actor) {
        List<Long> wanted = userIds.stream().filter(id -> !id.equals(actor.userId())).sorted().toList();
        Set<Long> found = userRepository.findWithRoleByIdIn(wanted).stream()
                .filter(u -> u.canSignIn() && !u.getRole().isAdministrator()).map(User::getId)
                .collect(Collectors.toSet());
        wanted.stream().filter(id -> !found.contains(id)).findFirst().ifPresent(id -> {
            throw new NotFoundException("User " + id + " was not found");
        });
        return wanted;
    }

    private LiveEvent event(ChatRoom room) {
        return chatAccess.toMembers(LiveEvent.of(LiveResource.CHAT, room.getId()), room);
    }

    private void tellMembers(ChatRoom room) {
        livePublisher.publish(event(room));
    }

    private ChatResponse view(ChatRoom room, Actor actor) {
        return listRepository.findOne(actor, room.getId()).orElseThrow();
    }
}
