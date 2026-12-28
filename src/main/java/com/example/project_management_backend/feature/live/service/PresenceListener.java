package com.example.project_management_backend.feature.live.service;

import java.util.Set;

/** Wants to know who comes and goes. Is called in the transaction that writes it down. */
public interface PresenceListener {

    void presenceChanged(Set<Long> userIds);
}
