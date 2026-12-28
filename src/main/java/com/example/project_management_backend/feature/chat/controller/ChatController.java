package com.example.project_management_backend.feature.chat.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.chat.dto.AddMembersRequest;
import com.example.project_management_backend.feature.chat.dto.ChatMemberResponse;
import com.example.project_management_backend.feature.chat.dto.ChatMessageResponse;
import com.example.project_management_backend.feature.chat.dto.ChatResponse;
import com.example.project_management_backend.feature.chat.dto.ChatUnreadResponse;
import com.example.project_management_backend.feature.chat.dto.ChatUserResponse;
import com.example.project_management_backend.feature.chat.dto.DirectChatRequest;
import com.example.project_management_backend.feature.chat.dto.EditMessageRequest;
import com.example.project_management_backend.feature.chat.dto.GroupRequest;
import com.example.project_management_backend.feature.chat.dto.MessageRequest;
import com.example.project_management_backend.feature.chat.dto.MessagesResponse;
import com.example.project_management_backend.feature.chat.dto.ReadRequest;
import com.example.project_management_backend.feature.chat.dto.RenameGroupRequest;
import com.example.project_management_backend.feature.chat.enums.ChatType;
import com.example.project_management_backend.feature.chat.enums.DeleteFor;
import com.example.project_management_backend.feature.chat.service.ChatGroupService;
import com.example.project_management_backend.feature.chat.service.ChatMessageService;
import com.example.project_management_backend.feature.chat.service.ChatService;
import com.example.project_management_backend.feature.live.dto.Presence;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Chats", description = "Direct chats, groups and the rooms of projects")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final ChatGroupService groupService;
    private final ChatMessageService messageService;

    @Operation(summary = "Your chats with the last message and the unread count, the newest first. "
            + "Search looks in the name of the person, group or project.")
    @GetMapping("/chats")
    public ApiResponse<PageResponse<ChatResponse>> list(
            @RequestParam(name = "type", required = false) ChatType type,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Chats fetched",
                chatService.list(type, new ListQuery(search, null, page, size)));
    }

    @Operation(summary = "Unread messages in all your chats, for the badge in the menu")
    @GetMapping("/chats/unread-count")
    public ApiResponse<ChatUnreadResponse> unreadCount() {
        return ApiResponse.success("Unread count fetched", chatService.countUnread());
    }

    @Operation(summary = "Everybody you can write to, by name. Search looks in full name and username.")
    @GetMapping("/chats/users")
    public ApiResponse<PageResponse<ChatUserResponse>> users(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Users fetched", chatService.users(new ListQuery(search, null, page, size)));
    }

    @Operation(summary = "Who of these users is online, for example ?userIds=3,4")
    @GetMapping("/chats/presence")
    public ApiResponse<List<Presence>> presence(
            @RequestParam("userIds") @Size(min = 1, max = 100) Set<Long> userIds) {
        return ApiResponse.success("Online status fetched", chatService.presence(userIds));
    }

    @Operation(summary = "Open the chat with a person. The first time it is created.")
    @PostMapping("/chats/direct")
    public ApiResponse<ChatResponse> openDirect(@Valid @RequestBody DirectChatRequest request) {
        return ApiResponse.success("Chat opened", chatService.openDirect(request.userId()));
    }

    @Operation(summary = "Create a group. You manage it.")
    @PostMapping("/chats/groups")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ChatResponse> createGroup(@Valid @RequestBody GroupRequest request) {
        return ApiResponse.success("Group created", groupService.create(request));
    }

    @Operation(summary = "The chat of a project")
    @GetMapping("/projects/{projectId}/chat")
    public ApiResponse<ChatResponse> openProject(@PathVariable("projectId") Long projectId) {
        return ApiResponse.success("Chat opened", chatService.openProject(projectId));
    }

    @Operation(summary = "One chat")
    @GetMapping("/chats/{id}")
    public ApiResponse<ChatResponse> get(@PathVariable("id") Long id) {
        return ApiResponse.success("Chat fetched", chatService.get(id));
    }

    @Operation(summary = "Rename a group you manage")
    @PutMapping("/chats/{id}")
    public ApiResponse<ChatResponse> rename(@PathVariable("id") Long id,
            @Valid @RequestBody RenameGroupRequest request) {
        return ApiResponse.success("Group renamed", groupService.rename(id, request.name()));
    }

    @Operation(summary = "Who is in a chat, by name. Search looks in the full name.")
    @GetMapping("/chats/{id}/members")
    public ApiResponse<PageResponse<ChatMemberResponse>> members(@PathVariable("id") Long id,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Members fetched",
                chatService.members(id, new ListQuery(search, null, page, size)));
    }

    @Operation(summary = "Add people to a group you manage. They see what is written from now on.")
    @PostMapping("/chats/{id}/members")
    public ApiResponse<ChatResponse> addMembers(@PathVariable("id") Long id,
            @Valid @RequestBody AddMembersRequest request) {
        return ApiResponse.success("Members added", groupService.addMembers(id, request.userIds()));
    }

    @Operation(summary = "Remove somebody from a group you manage, or leave a group with your own id")
    @DeleteMapping("/chats/{id}/members/{userId}")
    public ApiResponse<Void> removeMember(@PathVariable("id") Long id, @PathVariable("userId") Long userId) {
        groupService.removeMember(id, userId);
        return ApiResponse.success("Member removed", null);
    }

    @Operation(summary = "A part of the messages, oldest first. Without before and after: the newest ones. "
            + "before: older ones than this message, for scrolling up. after: newer ones, for live updates.")
    @GetMapping("/chats/{id}/messages")
    public ApiResponse<MessagesResponse> messages(@PathVariable("id") Long id,
            @RequestParam(name = "before", required = false) @Min(1) Long before,
            @RequestParam(name = "after", required = false) @Min(0) Long after,
            @RequestParam(name = "limit", defaultValue = "30") @Min(1) @Max(100) int limit) {
        return ApiResponse.success("Messages fetched", messageService.list(id, before, after, limit));
    }

    @Operation(summary = "Send a message, answer one with replyToId, or mention people of the chat, "
            + "who get a notification")
    @PostMapping("/chats/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ChatMessageResponse> send(@PathVariable("id") Long id,
            @Valid @RequestBody MessageRequest request) {
        return ApiResponse.success("Message sent", messageService.send(id, request));
    }

    @Operation(summary = "Tell that you have seen the messages up to this one. "
            + "Notifications about mentions in them disappear.")
    @PatchMapping("/chats/{id}/read")
    public ApiResponse<Void> markRead(@PathVariable("id") Long id, @Valid @RequestBody ReadRequest request) {
        chatService.markRead(id, request.messageId());
        return ApiResponse.success("Marked as read", null);
    }

    @Operation(summary = "One message, for example after a live update told that it changed")
    @GetMapping("/chat-messages/{id}")
    public ApiResponse<ChatMessageResponse> message(@PathVariable("id") Long id) {
        return ApiResponse.success("Message fetched", messageService.get(id));
    }

    @Operation(summary = "Edit your own message. Send all mentions again; only new ones are told.")
    @PutMapping("/chat-messages/{id}")
    public ApiResponse<ChatMessageResponse> edit(@PathVariable("id") Long id,
            @Valid @RequestBody EditMessageRequest request) {
        return ApiResponse.success("Message updated", messageService.edit(id, request));
    }

    @Operation(summary = "Delete a message. for=ME: only you do not see it any more. for=EVERYONE: your own message "
            + "within an hour; in the chat of a project its owner can delete every message.")
    @DeleteMapping("/chat-messages/{id}")
    public ApiResponse<Void> delete(@PathVariable("id") Long id, @RequestParam("for") DeleteFor who) {
        messageService.delete(id, who);
        return ApiResponse.success("Message deleted", null);
    }
}
