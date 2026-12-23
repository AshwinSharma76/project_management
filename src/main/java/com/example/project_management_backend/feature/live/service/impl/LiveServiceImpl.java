package com.example.project_management_backend.feature.live.service.impl;

import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.live.service.LiveListener;
import com.example.project_management_backend.feature.live.service.LiveService;
import com.example.project_management_backend.feature.live.service.LiveStreams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@RequiredArgsConstructor
public class LiveServiceImpl implements LiveService {

    private final LiveStreams streams;
    private final LiveListener listener;
    private final CurrentActorProvider currentActorProvider;

    @Override
    public SseEmitter open() {
        SseEmitter emitter = streams.open(currentActorProvider.current().userId());
        listener.ensureRunning();
        // Otherwise the listener tells everybody as soon as it is ready
        if (listener.isListening()) {
            streams.sendReady(emitter);
        }
        return emitter;
    }
}
