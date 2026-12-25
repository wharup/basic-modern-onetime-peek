package com.example.lms.identity.common;

import java.util.List;

import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 코드로 정의한 기본 역할과 그 권한 부여(API 정의서 6.4). 시드의 원본이며, 시스템 관리자 역할에서 뺄 수 없는 권한을 판단할 때도 쓴다.
 * 권한 코드는 {@link Permissions}의 상수로 적는다.
 */
public final class PermissionCatalog {

    /** 시스템 관리자 역할(SYSTEM_ADMIN)에서 뺄 수 없는 시스템 관리 권한 */
    public static final List<String> SYSTEM_ADMIN_PERMISSIONS = List.of(
            Permissions.USER_READ, Permissions.USER_CREATE, Permissions.USER_UPDATE, Permissions.USER_EXPORT,
            Permissions.USER_IMPORT, Permissions.ROLE_READ, Permissions.ROLE_CREATE, Permissions.ROLE_UPDATE,
            Permissions.ROLE_DELETE, Permissions.USER_ROLE_READ, Permissions.USER_ROLE_UPDATE,
            Permissions.USER_ROLE_DELETE, Permissions.USER_ROLE_EXPORT);

    /** 기본 역할 */
    public static final List<RoleDefinition> ROLES = List.of(
            new RoleDefinition(Roles.LEARNER, "학습자",
                    "차수 조회, 수강 신청, 진도, 과제, 시험, 설문 학습 활동, 공지 조회", List.of(
                            Permissions.CLASS_READ, Permissions.LESSON_READ, Permissions.ENROLLMENT_READ,
                            Permissions.ENROLLMENT_CREATE, Permissions.ENROLLMENT_DELETE, Permissions.PROGRESS_READ,
                            Permissions.PROGRESS_UPDATE, Permissions.ASSIGNMENT_READ, Permissions.SUBMISSION_READ,
                            Permissions.SUBMISSION_CREATE, Permissions.SUBMISSION_UPDATE, Permissions.EXAM_READ,
                            Permissions.EXAM_ATTEMPT_READ, Permissions.EXAM_ATTEMPT_CREATE,
                            Permissions.EXAM_ATTEMPT_UPDATE, Permissions.EXAM_ATTEMPT_SUBMIT, Permissions.SURVEY_READ,
                            Permissions.SURVEY_RESPONSE_CREATE, Permissions.NOTICE_READ,
                            Permissions.NOTICE_READ_CREATE)),
            new RoleDefinition(Roles.SYSTEM_ADMIN, "시스템 관리자",
                    "사용자, 역할, 권한 관리 전용", SYSTEM_ADMIN_PERMISSIONS),
            new RoleDefinition(Roles.COURSE_DEVELOPER, "과정 개발자",
                    "과정 개발 프로젝트 및 개발 커리큘럼 설계", List.of(
                            Permissions.DEV_PROJECT_READ, Permissions.DEV_PROJECT_CREATE,
                            Permissions.DEV_PROJECT_UPDATE, Permissions.DEV_PROJECT_SUBMIT,
                            Permissions.DEV_CURRICULUM_READ, Permissions.DEV_CURRICULUM_CREATE,
                            Permissions.DEV_CURRICULUM_UPDATE, Permissions.DEV_CURRICULUM_DELETE,
                            Permissions.DEV_CURRICULUM_IMPORT, Permissions.COURSE_READ)),
            new RoleDefinition(Roles.COURSE_DEV_MANAGER, "과정 개발 관리자",
                    "개발 프로젝트 검수 승인, 반려, 담당자 지정 및 과정 등록", List.of(
                            Permissions.DEV_PROJECT_READ, Permissions.DEV_PROJECT_CREATE,
                            Permissions.DEV_PROJECT_APPROVE, Permissions.DEV_PROJECT_REJECT,
                            Permissions.DEV_PROJECT_ASSIGN, Permissions.DEV_PROJECT_DELETE,
                            Permissions.DEV_CURRICULUM_READ, Permissions.DEV_CURRICULUM_EXPORT,
                            Permissions.COURSE_READ, Permissions.COURSE_UPDATE, Permissions.COURSE_PUBLISH,
                            Permissions.COURSE_DEPRECATE, Permissions.COURSE_EXPORT)),
            new RoleDefinition(Roles.COURSE_MANAGER, "과정 총괄 관리자",
                    "차수 개설, 운영자와 강사 지정, 전체 차수의 현황 조회와 추출", List.of(
                            Permissions.CLASS_READ, Permissions.CLASS_CREATE, Permissions.CLASS_ASSIGN,
                            Permissions.CLASS_EXPORT, Permissions.COURSE_READ, Permissions.LESSON_READ,
                            Permissions.ENROLLMENT_READ, Permissions.ENROLLMENT_EXPORT, Permissions.PROGRESS_READ,
                            Permissions.PROGRESS_EXPORT, Permissions.ASSIGNMENT_READ, Permissions.SUBMISSION_READ,
                            Permissions.SUBMISSION_EXPORT, Permissions.EXAM_READ, Permissions.EXAM_ATTEMPT_READ,
                            Permissions.EXAM_ATTEMPT_EXPORT, Permissions.EXAM_ANSWER_READ,
                            Permissions.EXAM_ANSWER_EXPORT)),
            new RoleDefinition(Roles.COURSE_OPERATOR, "과정 운영자",
                    "담당 차수의 운영, 수강 신청 관리, 평가, 공지, 설문 관리", List.of(
                            Permissions.CLASS_READ, Permissions.CLASS_UPDATE, Permissions.CLASS_OPEN,
                            Permissions.CLASS_CLOSE, Permissions.CLASS_EXPORT, Permissions.LESSON_READ,
                            Permissions.LESSON_CREATE, Permissions.LESSON_UPDATE, Permissions.LESSON_DELETE,
                            Permissions.LESSON_IMPORT, Permissions.ENROLLMENT_READ, Permissions.ENROLLMENT_APPROVE,
                            Permissions.ENROLLMENT_REJECT, Permissions.ENROLLMENT_CANCEL,
                            Permissions.ENROLLMENT_EXPORT, Permissions.PROGRESS_READ, Permissions.PROGRESS_EXPORT,
                            Permissions.ASSIGNMENT_READ, Permissions.ASSIGNMENT_CREATE, Permissions.ASSIGNMENT_UPDATE,
                            Permissions.ASSIGNMENT_DELETE, Permissions.SUBMISSION_READ, Permissions.SUBMISSION_EXPORT,
                            Permissions.EXAM_READ, Permissions.EXAM_CREATE, Permissions.EXAM_UPDATE,
                            Permissions.EXAM_DELETE, Permissions.EXAM_ATTEMPT_READ, Permissions.EXAM_ATTEMPT_EXPORT,
                            Permissions.EXAM_ANSWER_READ, Permissions.EXAM_ANSWER_EXPORT, Permissions.NOTICE_READ,
                            Permissions.NOTICE_CREATE, Permissions.NOTICE_UPDATE, Permissions.NOTICE_DELETE,
                            Permissions.NOTICE_PUBLISH, Permissions.NOTICE_ARCHIVE, Permissions.NOTICE_READ_CREATE,
                            Permissions.SURVEY_READ, Permissions.SURVEY_CREATE, Permissions.SURVEY_UPDATE,
                            Permissions.SURVEY_DELETE, Permissions.SURVEY_RESPONSE_READ,
                            Permissions.SURVEY_RESPONSE_EXPORT)),
            new RoleDefinition(Roles.COURSE_INSTRUCTOR, "강사",
                    "담당 차수와 수강 현황 조회, 과제/서술형 채점, 성적 추출, 공지 조회", List.of(
                            Permissions.CLASS_READ, Permissions.LESSON_READ, Permissions.ENROLLMENT_READ,
                            Permissions.PROGRESS_READ, Permissions.PROGRESS_EXPORT, Permissions.ASSIGNMENT_READ,
                            Permissions.SUBMISSION_READ, Permissions.SUBMISSION_GRADE, Permissions.SUBMISSION_EXPORT,
                            Permissions.EXAM_READ, Permissions.EXAM_ATTEMPT_READ, Permissions.EXAM_ATTEMPT_EXPORT,
                            Permissions.EXAM_ANSWER_READ, Permissions.EXAM_ANSWER_GRADE,
                            Permissions.EXAM_ANSWER_EXPORT, Permissions.NOTICE_READ, Permissions.NOTICE_READ_CREATE)),
            new RoleDefinition(Roles.NOTICE_MANAGER, "공지 관리자",
                    "전체 및 차수 공지 작성, 삭제, 게시, 보관", List.of(
                            Permissions.NOTICE_READ, Permissions.NOTICE_CREATE, Permissions.NOTICE_UPDATE,
                            Permissions.NOTICE_DELETE, Permissions.NOTICE_PUBLISH, Permissions.NOTICE_ARCHIVE)),
            new RoleDefinition(Roles.SURVEY_MANAGER, "설문 관리자",
                    "설문 등록, 수정 및 익명 집계 조회, 추출", List.of(
                            Permissions.SURVEY_READ, Permissions.SURVEY_CREATE, Permissions.SURVEY_UPDATE,
                            Permissions.SURVEY_DELETE, Permissions.SURVEY_RESPONSE_READ,
                            Permissions.SURVEY_RESPONSE_EXPORT)));

    private PermissionCatalog() {
    }

    /** 기본 역할의 정의 */
    @Getter
    @RequiredArgsConstructor
    public static class RoleDefinition {

        private final String code;

        private final String name;

        private final String description;

        private final List<String> permissions;
    }
}
