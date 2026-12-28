package com.example.project_management_backend.feature.notification.service.impl;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.mail.MailService;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.notification.dto.ChannelPreference;
import com.example.project_management_backend.feature.notification.dto.PreferencesRequest;
import com.example.project_management_backend.feature.notification.dto.PreferencesResponse;
import com.example.project_management_backend.feature.notification.entity.NotificationPreference;
import com.example.project_management_backend.feature.notification.enums.NotificationType;
import com.example.project_management_backend.feature.notification.repository.NotificationPreferenceRepository;
import com.example.project_management_backend.feature.notification.service.NotificationPreferenceService;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class NotificationPreferenceServiceImpl implements NotificationPreferenceService {

    private final NotificationPreferenceRepository preferenceRepository;
    private final MailService mailService;
    private final CurrentActorProvider currentActorProvider;

    @Override
    @Transactional(readOnly = true)
    public PreferencesResponse mine() {
        Long userId = currentActorProvider.current().userId();
        return response(userId, byType(userId));
    }

    @Override
    public PreferencesResponse changeMine(PreferencesRequest request) {
        if (request.preferences() == null && request.taskReminderDays() == null) {
            throw new BadRequestException("Send preferences or taskReminderDays");
        }
        Long userId = currentActorProvider.current().userId();
        List<ChannelPreference> changes = request.preferences() == null ? List.of() : request.preferences();
        Map<NotificationType, NotificationPreference> stored = byType(userId);
        for (ChannelPreference wanted : changes) {
            stored.computeIfAbsent(wanted.type(), type -> new NotificationPreference(userId, type))
                    .change(wanted.inApp(), wanted.email());
        }
        preferenceRepository.saveAllAndFlush(stored.values());
        if (request.taskReminderDays() != null) {
            preferenceRepository.saveReminderDays(userId, request.taskReminderDays());
        }
        log.info("Notification preferences changed: userId={}, types={}, taskReminderDays={}",
                userId, changes.size(), request.taskReminderDays());
        return response(userId, stored);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, ChannelPreference> channels(NotificationType type, Collection<Long> userIds) {
        Map<Long, ChannelPreference> channels = new HashMap<>();
        userIds.forEach(id -> channels.put(id, channel(type, null)));
        preferenceRepository.findByTypeAndUserIdIn(type, userIds)
                .forEach(p -> channels.put(p.getUserId(), channel(type, p)));
        return channels;
    }

    private Map<NotificationType, NotificationPreference> byType(Long userId) {
        Map<NotificationType, NotificationPreference> byType = new EnumMap<>(NotificationType.class);
        preferenceRepository.findByUserId(userId).forEach(p -> byType.put(p.getType(), p));
        return byType;
    }

    private PreferencesResponse response(Long userId, Map<NotificationType, NotificationPreference> stored) {
        return new PreferencesResponse(mailService.isConfigured(),
                preferenceRepository.findReminderDays(userId).orElse(USUAL_REMINDER_DAYS), Stream.of(NotificationType.values())
                .map(type -> channel(type, stored.get(type))).toList());
    }

    private static ChannelPreference channel(NotificationType type, NotificationPreference stored) {
        return stored == null ? new ChannelPreference(type, true, type.isEmailByDefault())
                : new ChannelPreference(type, stored.isInApp(), stored.isEmail());
    }
}
