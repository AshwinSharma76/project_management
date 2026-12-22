--liquibase formatted sql

--changeset pm:002-seed-permissions
INSERT INTO permissions (code, module, description) VALUES
    ('USER_VIEW',              'USERS',    'View users'),
    ('USER_CREATE',            'USERS',    'Create users'),
    ('USER_UPDATE',            'USERS',    'Update users and their role'),
    ('USER_STATUS',            'USERS',    'Activate or deactivate users'),
    ('ROLE_VIEW',              'ROLES',    'View roles and permissions'),
    ('ROLE_CREATE',            'ROLES',    'Create roles'),
    ('ROLE_UPDATE',            'ROLES',    'Update roles'),
    ('ROLE_STATUS',            'ROLES',    'Activate or deactivate roles'),
    ('ROLE_PERMISSION_MANAGE', 'ROLES',    'Assign or revoke role permissions'),
    ('PROJECT_VIEW',           'PROJECTS', 'View projects'),
    ('PROJECT_CREATE',         'PROJECTS', 'Create projects'),
    ('PROJECT_UPDATE',         'PROJECTS', 'Update projects'),
    ('PROJECT_ARCHIVE',        'PROJECTS', 'Archive projects'),
    ('PROJECT_MEMBER_MANAGE',  'PROJECTS', 'Add or remove project members'),
    ('TASK_VIEW',              'TASKS',    'View tasks'),
    ('TASK_CREATE',            'TASKS',    'Create tasks'),
    ('TASK_UPDATE',            'TASKS',    'Update and assign tasks'),
    ('TASK_STATUS',            'TASKS',    'Change task status'),
    ('TASK_COMMENT',           'TASKS',    'Comment on tasks');
--rollback DELETE FROM permissions;

--changeset pm:002-seed-roles
INSERT INTO roles (name, description, level) VALUES
    ('Super Admin', 'Full control over the entire system', 1),
    ('Admin',       'Manages users, lower-level roles and projects', 2),
    ('Manager',     'Manages projects, team members and tasks', 3),
    ('Member',      'Works on assigned projects and tasks', 4);
--rollback DELETE FROM roles;

--changeset pm:002-seed-role-permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON
       r.name IN ('Super Admin', 'Admin')
    OR (r.name = 'Manager' AND (p.module IN ('PROJECTS', 'TASKS') OR p.code = 'USER_VIEW'))
    OR (r.name = 'Member'  AND p.code IN ('PROJECT_VIEW', 'TASK_VIEW', 'TASK_STATUS', 'TASK_COMMENT'));
--rollback DELETE FROM role_permissions;
