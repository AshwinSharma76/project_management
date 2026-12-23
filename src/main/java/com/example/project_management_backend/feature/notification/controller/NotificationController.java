package com.example.project_management_backend.feature.notification.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.notification.dto.NotificationResponse;
import com.example.project_management_backend.feature.notification.dto.PreferencesRequest;
import com.example.project_management_backend.feature.notification.dto.PreferencesResponse;
import com.example.project_management_backend.feature.notification.dto.UnreadCountResponse;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.notification.service.NotificationPreferenceService;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Notifications", description = "New tasks and comments for the current user")
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationPreferenceService preferenceService;

    @Operation(summary = "List your notifications, newest first. Search looks in person, task title and project name. "
            + "Sort: createdAt, actor.")
    @GetMapping
    public ApiResponse<PageResponse<NotificationResponse>> list(
            @RequestParam(name = "unreadOnly", defaultValue = "false") boolean unreadOnly,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "type", required = false) NotificationType type,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Notifications fetched",
                notificationService.listMine(unreadOnly, type, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "How you want to hear about each type: in the app, by email, both or not at all")
    @GetMapping("/preferences")
    public ApiResponse<PreferencesResponse> preferences() {
        return ApiResponse.success("Preferences fetched", preferenceService.mine());
    }

    @Operation(summary = "Change your preferences. Types that are left out stay as they are.")
    @PutMapping("/preferences")
    public ApiResponse<PreferencesResponse> changePreferences(@Valid @RequestBody PreferencesRequest request) {
        return ApiResponse.success("Preferences updated", preferenceService.changeMine(request));
    }

    @Operation(summary = "Number of unread notifications, for the badge on the bell")
    @GetMapping("/unread-count")
    public ApiResponse<UnreadCountResponse> unreadCount() {
        return ApiResponse.success("Unread count fetched", new UnreadCountResponse(notificationService.countUnread()));
    }

    @Operation(summary = "Mark one notification as read")
    @PatchMapping("/{id}/read")
    public ApiResponse<Void> markRead(@PathVariable("id") Long id) {
        notificationService.markRead(id);
        return ApiResponse.success("Notification marked as read", null);
    }

    @Operation(summary = "Mark all your notifications as read")
    @PatchMapping("/read-all")
    public ApiResponse<Void> markAllRead() {
        notificationService.markAllRead();
        return ApiResponse.success("All notifications marked as read", null);
    }
}
