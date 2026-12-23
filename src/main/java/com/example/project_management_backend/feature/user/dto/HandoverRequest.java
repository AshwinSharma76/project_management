package com.example.project_management_backend.feature.user.dto;

/**
 * Who takes over. What is left out stays with the user.
 *
 * @param tasksTo joins the team of a project where needed
 * @param projectsTo new owner of the projects
 * @param teamTo new reporting manager of the team
 */
public record HandoverRequest(Long tasksTo, Long projectsTo, Long teamTo) {
}
