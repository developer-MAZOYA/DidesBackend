package org.dides.studentmanagement.enums;

public enum Permission {
    // Users
    USER_READ, USER_CREATE, USER_UPDATE, USER_DELETE,

    // Admissions
    ADMISSION_READ, ADMISSION_CREATE, ADMISSION_UPDATE,
    ADMISSION_DELETE, ADMISSION_APPROVE,

    // Students
    STUDENT_READ, STUDENT_CREATE, STUDENT_UPDATE, STUDENT_DELETE,

    // Courses
    COURSE_READ, COURSE_CREATE, COURSE_UPDATE, COURSE_DELETE,

    FINANCE_CLEAR, FINANCE_VIEW, ACADEMIC_MANAGE, SCORE_ASSIGNED, ACCOMMODATION_MANAGE,

    // Reports
    REPORT_VIEW, REPORT_EXPORT,

    // System
    SYSTEM_SETTINGS, ROLE_MANAGE, AUDIT_VIEW;

    public static java.util.Set<Permission> delegable() {
        var permissions = java.util.EnumSet.allOf(Permission.class);
        permissions.removeAll(java.util.EnumSet.of(USER_CREATE, USER_UPDATE, USER_DELETE, ROLE_MANAGE, SYSTEM_SETTINGS));
        return permissions;
    }
}
