package com.example.project_management_backend.common.security;

/** Codes checked in code. Each one must match a row seeded in the permissions table. */
public final class PermissionCode {

    public static final String USER_VIEW = "USER_VIEW";
    public static final String USER_CREATE = "USER_CREATE";
    public static final String USER_UPDATE = "USER_UPDATE";
    public static final String USER_STATUS = "USER_STATUS";
    public static final String ROLE_VIEW = "ROLE_VIEW";
    public static final String ROLE_CREATE = "ROLE_CREATE";
    public static final String ROLE_UPDATE = "ROLE_UPDATE";
    public static final String ROLE_STATUS = "ROLE_STATUS";
    public static final String ROLE_PERMISSION_MANAGE = "ROLE_PERMISSION_MANAGE";

    public static final String PROJECT_VIEW = "PROJECT_VIEW";
    public static final String PROJECT_VIEW_ALL = "PROJECT_VIEW_ALL";
    public static final String PROJECT_CREATE = "PROJECT_CREATE";
    public static final String PROJECT_UPDATE = "PROJECT_UPDATE";
    public static final String PROJECT_ARCHIVE = "PROJECT_ARCHIVE";
    public static final String PROJECT_MEMBER_MANAGE = "PROJECT_MEMBER_MANAGE";

    public static final String TASK_VIEW = "TASK_VIEW";
    public static final String TASK_CREATE = "TASK_CREATE";
    public static final String TASK_UPDATE = "TASK_UPDATE";
    public static final String TASK_STATUS = "TASK_STATUS";
    public static final String TASK_COMMENT = "TASK_COMMENT";

    public static final String ATTENDANCE_VIEW = "ATTENDANCE_VIEW";
    public static final String ATTENDANCE_MANAGE = "ATTENDANCE_MANAGE";
    public static final String ATTENDANCE_APPROVE = "ATTENDANCE_APPROVE";

    public static final String DEPARTMENT_MANAGE = "DEPARTMENT_MANAGE";
    public static final String LEAVE_APPROVE = "LEAVE_APPROVE";
    public static final String LEAVE_POLICY_MANAGE = "LEAVE_POLICY_MANAGE";

    private PermissionCode() {
    }
}
