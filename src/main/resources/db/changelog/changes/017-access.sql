--liquibase formatted sql

--changeset pm:017-create-user-permissions
-- What one user may do beyond (given) or below (not given) the role.
CREATE TABLE user_permissions (
    user_id         BIGINT      NOT NULL REFERENCES users (id),
    permission_code VARCHAR(50) NOT NULL REFERENCES permissions (code),
    given           BOOLEAN     NOT NULL,
    PRIMARY KEY (user_id, permission_code)
);
--rollback DROP TABLE user_permissions;

--changeset pm:017-access-permissions
INSERT INTO permissions (code, module, description) VALUES
    ('USER_ACCESS_MANAGE', 'USERS', 'Give permissions to or take them from single users'),
    ('ROLE_DELETE',        'ROLES', 'Delete roles');
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN ('USER_ACCESS_MANAGE', 'ROLE_DELETE')
WHERE r.name = 'Super Admin';
--rollback DELETE FROM role_permissions WHERE permission_id IN (SELECT id FROM permissions WHERE code IN ('USER_ACCESS_MANAGE', 'ROLE_DELETE'));
--rollback DELETE FROM permissions WHERE code IN ('USER_ACCESS_MANAGE', 'ROLE_DELETE');

--changeset pm:017-remove-predefined-roles
-- The administrator creates the roles. Predefined ones stay when they have users or were changed.
DELETE FROM role_permissions WHERE role_id IN (
    SELECT r.id FROM roles r WHERE r.name IN ('Admin', 'Manager', 'Member') AND r.updated_at = r.created_at
        AND NOT EXISTS (SELECT 1 FROM users u WHERE u.role_id = r.id));
DELETE FROM roles r WHERE r.name IN ('Admin', 'Manager', 'Member') AND r.updated_at = r.created_at
    AND NOT EXISTS (SELECT 1 FROM users u WHERE u.role_id = r.id);
--rollback SELECT 1;
