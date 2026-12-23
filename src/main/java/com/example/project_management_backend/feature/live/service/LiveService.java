package com.example.project_management_backend.feature.live.service;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface LiveService {

    /** Opens the stream of the current user. */
    SseEmitter open();
}
