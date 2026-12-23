--liquibase formatted sql

--changeset pm:018-explain-permissions
-- Shown next to the switches, so that an administrator knows what a permission does before giving it.
UPDATE permissions p SET description = d.description, updated_at = now() FROM (VALUES
    ('USER_VIEW',              'Can see the list of users below their own level, with role, department and manager.'),
    ('USER_CREATE',            'Can add new users and give them a role below their own level.'),
    ('USER_UPDATE',            'Can edit name, email, role, department, manager and shift of users below their own level, and reset their password.'),
    ('USER_STATUS',            'Can activate or deactivate users and hand over their work. A deactivated user is logged out and cannot log in.'),
    ('USER_ACCESS_MANAGE',     'Can give extra permissions to a single user or take some away, without changing the role.'),
    ('ROLE_VIEW',              'Can see the roles below their own level and what each role is allowed to do.'),
    ('ROLE_CREATE',            'Can create new roles below their own level.'),
    ('ROLE_UPDATE',            'Can change the name, description and level of a role.'),
    ('ROLE_STATUS',            'Can activate or deactivate a role. A role that still has users cannot be deactivated.'),
    ('ROLE_DELETE',            'Can delete a role for good. A role that still has users cannot be deleted.'),
    ('ROLE_PERMISSION_MANAGE', 'Can choose what a role is allowed to do. The change applies to every user with this role.'),
    ('PROJECT_VIEW',           'Can open the projects they own or are a member of. Other projects stay hidden.'),
    ('PROJECT_CREATE',         'Can start new projects and copy existing ones.'),
    ('PROJECT_UPDATE',         'Can edit the details, dates, status, owner and milestones of their own projects.'),
    ('PROJECT_ARCHIVE',        'Can archive their own projects and restore them. An archived project is read-only.'),
    ('PROJECT_MEMBER_MANAGE',  'Can add people to their own projects, remove them and set their role in the project.'),
    ('PROJECT_VIEW_ALL',       'Treats every project as their own, even without being in its team. Give it only to people who oversee all projects.'),
    ('TASK_VIEW',              'Can see the tasks, comments and progress of the projects they can open. Needed for everything else with tasks.'),
    ('TASK_CREATE',            'Can add tasks to their own projects and assign them to the team.'),
    ('TASK_UPDATE',            'Can edit the tasks of their own projects: title, priority, due date and who does the work.'),
    ('TASK_STATUS',            'Can move tasks assigned to them, or in their own projects, to another status, for example from To do to Done.'),
    ('TASK_COMMENT',           'Can write comments on tasks, reply and mention people of the project.'),
    ('ATTENDANCE_VIEW',        'Can see check-in, check-out, breaks and late days of users below their own level.'),
    ('ATTENDANCE_MANAGE',      'Can correct the attendance of users below their own level and set up shifts. Together with attendance approval, can decide on the corrections of all of them.'),
    ('ATTENDANCE_APPROVE',     'Can approve or reject attendance corrections of the people who report to them.'),
    ('DEPARTMENT_MANAGE',      'Can create, rename, activate and deactivate departments.'),
    ('LEAVE_APPROVE',          'Can approve or reject leave requests of the people who report to them, and see their leave balance.'),
    ('LEAVE_POLICY_MANAGE',    'Can set leave types, yearly limits, holidays and balances. Together with leave approval, can decide on the leave of everybody below their own level.')
) AS d (code, description) WHERE p.code = d.code;
--rollback SELECT 1;
