package com.example.project_management_backend.feature.project.enums;

/** What a user may do inside one project, next to the permissions of their system role. */
public enum ProjectRole {
    /** Everything. Set through the owner of the project, not in the team. */
    OWNER,
    /** Plans the work: creates and edits tasks and milestones, also without the permissions for it. */
    LEAD,
    /** Works on tasks and comments. */
    MEMBER,
    /** Only reads. */
    VIEWER
}
