package com.example.project_management_backend.feature.user.service.impl;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.common.security.PermissionCode;
import com.example.project_management_backend.feature.attendance.repository.ShiftRepository;
import com.example.project_management_backend.feature.department.dto.DepartmentSummary;
import com.example.project_management_backend.feature.project.entity.Project;
import com.example.project_management_backend.feature.project.entity.ProjectMember;
import com.example.project_management_backend.feature.project.enums.ProjectRole;
import com.example.project_management_backend.feature.project.repository.ProjectMemberRepository;
import com.example.project_management_backend.feature.project.repository.ProjectRepository;
import com.example.project_management_backend.feature.task.dto.ProjectTaskCount;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import com.example.project_management_backend.feature.user.dto.ProfileResponse;
import com.example.project_management_backend.feature.user.dto.ProfileResponse.ProfileProject;
import com.example.project_management_backend.feature.user.dto.ProfileResponse.WorkingHours;
import com.example.project_management_backend.feature.user.dto.RoleSummary;
import com.example.project_management_backend.feature.user.dto.UserSummary;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.example.project_management_backend.feature.user.service.ProfileService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfileServiceImpl implements ProfileService {

    private static final String EVERYTHING = "%";

    private final UserRepository userRepository;
    private final ShiftRepository shiftRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository memberRepository;
    private final TaskRepository taskRepository;
    private final CurrentActorProvider currentActorProvider;

    @Override
    public ProfileResponse myProfile() {
        Actor actor = currentActorProvider.current();
        User user = userRepository.findWithRoleById(actor.userId()).orElseThrow();
        WorkingHours shift = Optional.ofNullable(user.getShift()).or(shiftRepository::findByDefaultShiftTrue)
                .map(WorkingHours::from).orElse(null);
        List<UserSummary> team = userRepository.findByManagerIdAndActiveTrueOrderByFullNameAscIdAsc(user.getId())
                .stream().map(UserSummary::from).toList();
        return new ProfileResponse(user.getId(), user.getFullName(), user.getUsername(), user.getEmail(),
                RoleSummary.from(user.getRole()), DepartmentSummary.from(user.getDepartment()),
                UserSummary.from(user.getManager()), user.getJoiningDate(), shift, team, projects(actor),
                user.getCreatedAt());
    }

    /** Only own ones and those with the user in the team, also for somebody who may open every project. */
    private List<ProfileProject> projects(Actor actor) {
        if (!actor.permissions().contains(PermissionCode.PROJECT_VIEW)) {
            return List.of();
        }
        List<Project> projects = projectRepository.search(false, actor.userId(), false, null, null, EVERYTHING,
                Pageable.unpaged(Sort.by("name", "id"))).getContent();
        List<Long> ids = projects.stream().map(Project::getId).toList();
        Map<Long, ProjectRole> roles = memberRepository.findByUserIdAndProjectIdIn(actor.userId(), ids).stream()
                .collect(Collectors.toMap(m -> m.getProject().getId(), ProjectMember::getMemberRole));
        boolean seesTasks = actor.permissions().contains(PermissionCode.TASK_VIEW);
        Map<Long, Long> open = !seesTasks ? Map.of() : taskRepository.countOpen(actor.userId(), ids).stream()
                .collect(Collectors.toMap(ProjectTaskCount::projectId, ProjectTaskCount::open));
        return projects.stream().map(p -> new ProfileProject(p.getId(), p.getName(), p.getStatus(),
                p.getStartDate(), p.getEndDate(), UserSummary.from(p.getOwner()),
                p.isOwnedBy(actor.userId()) ? ProjectRole.OWNER : roles.get(p.getId()),
                seesTasks ? open.getOrDefault(p.getId(), 0L) : null)).toList();
    }
}
