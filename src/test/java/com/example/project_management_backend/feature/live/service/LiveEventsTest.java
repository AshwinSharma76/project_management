package com.example.project_management_backend.feature.live.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.project_management_backend.common.security.Actor;
import com.example.project_management_backend.common.security.CurrentActorProvider;
import com.example.project_management_backend.feature.department.entity.Department;
import com.example.project_management_backend.feature.department.repository.DepartmentRepository;
import com.example.project_management_backend.feature.live.dto.LiveEvent;
import com.example.project_management_backend.feature.live.enums.LiveResource;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.role.entity.Role;
import com.example.project_management_backend.feature.role.repository.RoleRepository;
import com.example.project_management_backend.feature.user.dto.EmploymentRequest;
import com.example.project_management_backend.feature.user.entity.User;
import com.example.project_management_backend.feature.user.repository.UserRepository;
import com.example.project_management_backend.feature.user.service.UserService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/** Which events the services publish. Runs against the local database; every test is rolled back. */
@SpringBootTest
@Transactional
class LiveEventsTest {

    @Autowired NotificationService notifications;
    @Autowired UserService userService;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired DepartmentRepository departments;
    @MockitoBean CurrentActorProvider actorProvider;
    @MockitoBean LiveEventPublisher publisher;

    @Test
    void readingNothingNewIsSilent() {
        User user = user("reader", roles.saveAndFlush(new Role("Test Ev Low", null, 40)));
        when(actorProvider.current()).thenReturn(new Actor(user.getId(), 40, Set.of()));
        assertThat(notifications.markAllRead()).isZero();
        verify(publisher, never()).publish(any());
    }

    @Test
    void movingAUserMovesTheirLeave() {
        Role high = roles.saveAndFlush(new Role("Test Ev High", null, 30));
        User from = user("from", high);
        User to = user("to", high);
        Department department = departments.saveAndFlush(new Department("Zq IT"));
        User user = user("moved", roles.saveAndFlush(new Role("Test Ev Low", null, 40)));
        user.changeEmployment(null, from, null);
        users.saveAndFlush(user);
        when(actorProvider.current()).thenReturn(new Actor(from.getId(), 1, Set.of("USER_UPDATE")));

        userService.changeEmployment(user.getId(), new EmploymentRequest(department.getId(), to.getId(), null, null));

        ArgumentCaptor<LiveEvent> events = ArgumentCaptor.forClass(LiveEvent.class);
        verify(publisher, atLeast(1)).publish(events.capture());
        List<LiveEvent> leave = events.getAllValues().stream().filter(e -> e.resource() == LiveResource.LEAVE)
                .toList();
        assertThat(leave).allSatisfy(e -> assertThat(e.userIds())
                .containsExactlyInAnyOrder(user.getId(), from.getId(), to.getId()));
        assertThat(leave).extracting(LiveEvent::departmentId).containsExactly(null, department.getId());
    }

    private User user(String name, Role role) {
        return users.saveAndFlush(new User("Zq " + name, "zq." + name, "zq." + name + "@example.com", "x", role));
    }
}
