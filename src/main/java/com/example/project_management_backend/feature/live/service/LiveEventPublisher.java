package com.example.project_management_backend.feature.live.service;

import com.example.project_management_backend.feature.live.dto.LiveEvent;

public interface LiveEventPublisher {

    /** Clients hear of it when the transaction of the caller is committed, and never after a rollback. */
    void publish(LiveEvent event);
}
