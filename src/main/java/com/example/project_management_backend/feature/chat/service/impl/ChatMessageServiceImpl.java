package com.example.project_management_backend.feature.chat.service.impl;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.ConflictException;
import com.example.project_management_backend.common.exception.NotFoundException;
import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.chat.dto.ChatMessageResponse;
import com.example.project_management_backend.feature.chat.dto.EditMessageRequest;
import com.example.project_management_backend.feature.chat.dto.MessageRequest;
import com.example.project_management_backend.feature.chat.dto.MessagesResponse;
import com.example.project_management_backend.feature.chat.entity.ChatMessage;
import com.example.project_management_backend.feature.chat.entity.ChatRoom;
import com.example.project_management_backend.feature.chat.enums.ChatType;
import com.example.project_management_backend.feature.chat.enums.DeleteFor;
import com.example.project_management_backend.feature.chat.repository.ChatMemberRepository;
import com.example.project_management_backend.feature.chat.repository.ChatMentionRepository;
import com.example.project_management_backend.feature.chat.repository.ChatMessageRepository;
import com.example.project_management_backend.feature.chat.repository.ChatRoomRepository;
import com.example.project_management_backend.feature.chat.service.ChatAccess;
import com.example.project_management_backend.feature.chat.service.ChatMessageService;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Never writes the text of a message into the log. */
@Slf4j
@Service
@Transactional
public class ChatMessageServiceImpl implements ChatMessageService {

    private final ChatMessageRepository messageRepository;
    private final ChatRoomRepository roomRepository;
    private final ChatMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final ChatMentionRepository mentionRepository;
    private final ChatAccess chatAccess;
    private final NotificationService notificationService;
    private final CurrentActorProvider currentActorProvider;
    private final LiveEventPublisher livePublisher;
    private final Duration deletableFor;

    public ChatMessageServiceImpl(ChatMessageRepository messageRepository, ChatRoomRepository roomRepository,
            ChatMemberRepository memberRepository, UserRepository userRepository,
            ChatMentionRepository mentionRepository, ChatAccess chatAccess, NotificationService notificationService,
            CurrentActorProvider currentActorProvider, LiveEventPublisher livePublisher,
            @Value("${app.chat.delete-for-everyone}") Duration deletableFor) {
        this.messageRepository = messageRepository;
        this.roomRepository = roomRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.mentionRepository = mentionRepository;
        this.chatAccess = chatAccess;
        this.notificationService = notificationService;
        this.currentActorProvider = currentActorProvider;
        this.livePublisher = livePublisher;
        this.deletableFor = deletableFor;
    }

    @Override
    @Transactional(readOnly = true)
    public MessagesResponse list(Long chatId, Long before, Long after, int limit) {
        if (before != null && after != null) {
            throw new BadRequestException("Send before or after, not both");
        }
        Actor actor = currentActorProvider.current();
        ChatAccess.Access access = chatAccess.find(chatId, actor);
        // One more than wanted tells whether there are more
        List<Long> ids = after == null
                ? messageRepository.findNewest(chatId, actor.userId(), access.fromId(),
                        before == null ? Long.MAX_VALUE : before, limit + 1)
                : messageRepository.findOldest(chatId, actor.userId(), Math.max(after, access.fromId()),
                        Long.MAX_VALUE, limit + 1);
        List<ChatMessage> messages = messageRepository.findByIdInOrderById(ids.stream().limit(limit).toList());
        Map<Long, List<UserSummary>> mentions = mentionRepository
                .findAll(messages.stream().map(ChatMessage::getId).toList());
        List<ChatMessageResponse> items = messages.stream()
                .map(m -> response(m, mentions.getOrDefault(m.getId(), List.of()), access, actor)).toList();
        return new MessagesResponse(items, ids.size() > limit);
    }

    @Override
    @Transactional(readOnly = true)
    public ChatMessageResponse get(Long id) {
        Actor actor = currentActorProvider.current();
        ChatAccess.Access access = accessTo(id, roomId -> chatAccess.find(roomId, actor));
        return response(visible(id, access, actor), access, actor);
    }

    @Override
    public ChatMessageResponse send(Long chatId, MessageRequest request) {
        Actor actor = currentActorProvider.current();
        ChatAccess.Access access = chatAccess.lock(chatId, actor);
        access.requireWriting();
        ChatMessage replyTo = request.replyToId() == null ? null : visible(request.replyToId(), access, actor);
        if (replyTo != null && replyTo.isDeleted()) {
            throw new ConflictException("The message you answer was deleted");
        }
        ChatMessage message = messageRepository.saveAndFlush(new ChatMessage(chatId,
                userRepository.findWithRoleById(actor.userId()).orElseThrow(), request.text(), replyTo,
                request.mentionAll()));
        Set<Long> readers = request.mentionAll() || !request.mentionedUserIds().isEmpty()
                ? mentionRepository.findReaders(access.room(), message.getId()) : Set.of();
        requireReaders(request.mentionedUserIds(), readers);
        mentionRepository.replace(message.getId(), request.mentionedUserIds());
        roomRepository.setLastMessage(chatId, message.getId(), message.getCreatedAt());
        if (access.room().getType() == ChatType.PROJECT) {
            memberRepository.markProjectRead(chatId, actor.userId(), message.getId());
        } else {
            memberRepository.markRead(chatId, actor.userId(), message.getId());
        }
        livePublisher.publish(chatAccess.toMembers(LiveEvent.of(LiveResource.CHAT, chatId), access.room()));
        // Whoever answers has read what was written before
        notificationService.chatRead(actor.userId(), chatId, message.getId());
        notificationService.chatMentioned(message, access.room(),
                request.mentionAll() ? readers : request.mentionedUserIds());
        log.debug("Chat message sent: id={}, chatId={}, byUserId={}", message.getId(), chatId, actor.userId());
        return response(message, access, actor);
    }

    @Override
    public ChatMessageResponse edit(Long id, EditMessageRequest request) {
        Actor actor = currentActorProvider.current();
        ChatAccess.Access access = accessTo(id, roomId -> chatAccess.lock(roomId, actor));
        ChatMessage message = visible(id, access, actor);
        if (!message.isBy(actor.userId())) {
            throw new AccessDeniedException("Only the author can edit a message");
        }
        access.requireWriting();
        if (message.isDeleted()) {
            throw new ConflictException("The message was deleted");
        }
        Set<Long> before = mentionRepository.find(id);
        Set<Long> wanted = request.mentionedUserIds();
        if (!message.getText().equals(request.text()) || !before.equals(wanted)
                || message.isMentionAll() != request.mentionAll()) {
            changeMentions(message, access.room(), before, request);
            message.edit(request.text(), request.mentionAll());
            messageRepository.saveAndFlush(message);
            tell(message, access);
        }
        return response(message, access, actor);
    }

    /** Tells only those who were not mentioned before, and takes back the notification of the others. */
    private void changeMentions(ChatMessage message, ChatRoom room, Set<Long> before, EditMessageRequest request) {
        Set<Long> readers = mentionRepository.findReaders(room, message.getId());
        Set<Long> added = new HashSet<>(request.mentionedUserIds());
        added.removeAll(before); // these may have left the chat since
        requireReaders(added, readers);
        mentionRepository.replace(message.getId(), request.mentionedUserIds());
        Set<Long> mentioned = new HashSet<>(request.mentionedUserIds());
        if (request.mentionAll()) {
            mentioned.addAll(readers);
        }
        notificationService.chatMentionsRemoved(message.getId(), mentioned);
        mentioned.removeAll(before);
        if (message.isMentionAll()) {
            mentioned.removeAll(readers);
        }
        notificationService.chatMentioned(message, room, mentioned);
    }

    private static void requireReaders(Set<Long> userIds, Set<Long> readers) {
        if (!readers.containsAll(userIds)) {
            throw new ConflictException("Only active people of this chat can be mentioned");
        }
    }

    @Override
    public void delete(Long id, DeleteFor who) {
        Actor actor = currentActorProvider.current();
        ChatAccess.Access access = accessTo(id, roomId -> chatAccess.lock(roomId, actor));
        ChatMessage message = visible(id, access, actor);
        if (who == DeleteFor.ME) {
            messageRepository.hide(id, actor.userId());
            notificationService.chatMentionRemoved(actor.userId(), id);
            // The other tabs of this user
            livePublisher.publish(LiveEvent.of(LiveResource.CHAT_MESSAGE, id).toUsers(actor.userId()));
            return;
        }
        if (message.isDeleted()) {
            return;
        }
        if (!access.moderator()) {
            if (!message.isBy(actor.userId())) {
                throw new AccessDeniedException("You can delete the messages of others only for yourself");
            }
            access.requireWriting();
            if (!isRecent(message)) {
                throw new ConflictException("It is too late to delete this message for everyone. "
                        + "You can still delete it for yourself.");
            }
        }
        message.delete(actor.userId());
        messageRepository.saveAndFlush(message);
        mentionRepository.replace(id, Set.of());
        notificationService.chatMentionsRemoved(id, Set.of());
        tell(message, access);
        log.info("Chat message deleted for everyone: id={}, chatId={}, own={}, byUserId={}",
                id, message.getRoomId(), message.isBy(actor.userId()), actor.userId());
    }

    private void tell(ChatMessage message, ChatAccess.Access access) {
        livePublisher.publish(chatAccess.toMembers(
                LiveEvent.of(LiveResource.CHAT_MESSAGE, message.getId()), access.room()));
    }

    /** The chat comes first: only then a change that was waited for is seen. */
    private ChatAccess.Access accessTo(Long id, Function<Long, ChatAccess.Access> access) {
        return access.apply(messageRepository.findRoomId(id).orElseThrow(() -> notFound(id)));
    }

    private ChatMessage visible(Long id, ChatAccess.Access access, Actor actor) {
        return messageRepository.findNewest(access.room().getId(), actor.userId(),
                        Math.max(access.fromId(), id - 1), id + 1, 1).stream().findFirst()
                .flatMap(found -> messageRepository.findByIdInOrderById(List.of(found)).stream().findFirst())
                .orElseThrow(() -> notFound(id));
    }

    private static NotFoundException notFound(Long id) {
        return new NotFoundException("Message " + id + " was not found");
    }

    private boolean isRecent(ChatMessage message) {
        return message.getCreatedAt().plus(deletableFor).isAfter(Instant.now());
    }

    private ChatMessageResponse response(ChatMessage m, ChatAccess.Access access, Actor actor) {
        return response(m, mentionRepository.findAll(List.of(m.getId())).getOrDefault(m.getId(), List.of()),
                access, actor);
    }

    private ChatMessageResponse response(ChatMessage m, List<UserSummary> mentions, ChatAccess.Access access,
            Actor actor) {
        boolean open = !m.isDeleted() && access.obstacle() == null;
        boolean own = m.isBy(actor.userId());
        return ChatMessageResponse.from(m, mentions, access.fromId(), open && own,
                open && (access.moderator() || own && isRecent(m)));
    }
}
