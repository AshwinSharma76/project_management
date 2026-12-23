package com.example.project_management_backend.feature.project.service;

import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.project.dto.ProjectMemberResponse;
import com.example.project_management_backend.feature.project.dto.ProjectRequest;
import com.example.project_management_backend.feature.project.dto.ProjectResponse;
import com.example.project_management_backend.feature.project.enums.ProjectStatus;
import java.util.List;
import java.util.Set;

public interface ProjectService {

    ProjectResponse create(ProjectRequest request);

    PageResponse<ProjectResponse> list(
            String search, ProjectStatus status, Long ownerId, boolean archived, int page, int size);

    ProjectResponse get(Long id);

    ProjectResponse update(Long id, ProjectRequest request);

    ProjectResponse changeArchived(Long id, boolean archived);

    List<ProjectMemberResponse> members(Long id);

    /** All or nothing; people who are already in the team are left as they are. */
    List<ProjectMemberResponse> addMembers(Long id, Set<Long> userIds);

    void removeMember(Long id, Long userId);
}
