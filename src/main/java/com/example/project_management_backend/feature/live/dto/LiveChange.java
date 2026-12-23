package com.example.project_management_backend.feature.live.dto;

import com.example.project_management_backend.feature.live.enums.LiveResource;

/**
 * All a client is told: no content, so nobody can see more here than through the normal APIs.
 *
 * @param id of the changed object, for comments of their task; null when several objects changed
 * @param projectId for everything inside a project
 */
public record LiveChange(LiveResource resource, Long id, Long projectId) {
}
