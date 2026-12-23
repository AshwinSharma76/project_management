package com.example.project_management_backend.feature.project.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.project.dto.CopyProjectRequest;
import com.example.project_management_backend.feature.project.dto.CopyProjectResponse;
import com.example.project_management_backend.feature.project.dto.ProjectMemberResponse;
import com.example.project_management_backend.feature.project.dto.ProjectRequest;
import com.example.project_management_backend.feature.project.dto.ProjectResponse;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import java.util.List;
import java.util.Set;

public interface ProjectService {

    ProjectResponse create(ProjectRequest request);

    PageResponse<ProjectResponse> list(ProjectStatus status, Long ownerId, boolean archived, ListQuery query);

    ProjectResponse get(Long id);

    ProjectResponse update(Long id, ProjectRequest request);

    ProjectResponse changeArchived(Long id, boolean archived);

    PageResponse<ProjectMemberResponse> members(Long id, ListQuery query);

    /** All or nothing; people who are already in the team are left as they are. */
    List<ProjectMemberResponse> addMembers(Long id, Set<Long> userIds, ProjectRole role);

    ProjectMemberResponse changeMemberRole(Long id, Long userId, ProjectRole role);

    /** A new project with the milestones, tasks and team of this one. */
    CopyProjectResponse copy(Long id, CopyProjectRequest request);

    void removeMember(Long id, Long userId);
}
