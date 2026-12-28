package com.example.project_management_backend.feature.chat.service.impl;

import com.example.project_management_backend.feature.chat.repository.ChatMemberRepository;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.live.service.LiveEventPublisher;
import com.example.project_management_backend.feature.live.service.PresenceListener;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Tells the people somebody writes with, as far as they are online themselves. */
@Component
@RequiredArgsConstructor
public class ChatPresenceListener implements PresenceListener {

    /** A notification of the database holds 8000 bytes. */
    private static final int MAX_RECEIVERS = 500;

    private final ChatMemberRepository memberRepository;
    private final LiveEventPublisher livePublisher;

    @Override
    public void presenceChanged(Set<Long> userIds) {
        memberRepository.findOnlinePartners(userIds).forEach((userId, partners) -> livePublisher.publish(
                LiveEvent.of(LiveResource.PRESENCE, userId)
                        .toUsers(partners.stream().limit(MAX_RECEIVERS).toArray(Long[]::new))));
    }
}
