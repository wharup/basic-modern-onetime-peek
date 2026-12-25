package com.example.lms.identity.common;

import java.util.List;
import java.util.stream.Stream;

import com.example.lms.security.Roles;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 코드로 정의한 권한 전체와 기본 역할의 권한 부여(API 정의서 6.3, 6.4). 시드의 원본이며, 시스템 관리자 역할에서 뺄 수 없는 권한을
 * 판단할 때도 쓴다. 다른 모듈의 권한 상수를 참조하면 의존이 순환하므로 권한 코드를 문자열로 적는다.
 */
public final class PermissionCatalog {

    /** 권한 코드(resource:action) 전체 */
    public static final List<String> PERMISSIONS = Stream.of(
            permissions("dev_project", "read, create, update, delete, submit, approve, reject, assign"),
            permissions("dev_curriculum", "read, create, update, delete, export, import"),
            permissions("course", "read, update, export, publish, deprecate"),
            permissions("class", "read, create, update, export, assign, open, close"),
            permissions("lesson", "read, create, update, delete, import"),
            permissions("enrollment", "read, create, delete, export, approve, reject, cancel"),
            permissions("progress", "read, update, export"),
            permissions("assignment", "read, create, update, delete"),
            permissions("submission", "read, create, update, export, grade"),
            permissions("exam", "read, create, update, delete"),
            permissions("exam_attempt", "read, create, update, export, submit"),
            permissions("exam_answer", "read, export, grade"),
            permissions("survey", "read, create, update, delete"),
            permissions("survey_response", "read, create, export"),
            permissions("notice", "read, create, update, delete, publish, archive"),
            permissions("notice_read", "create"),
            permissions("user", "read, create, update, export, import"),
            permissions("role", "read, create, update, delete"),
            permissions("user_role", "read, update, delete, export"))
            .flatMap(List::stream)
            .toList();

    /** 시스템 관리자 역할(SYSTEM_ADMIN)에서 뺄 수 없는 시스템 관리 권한 */
    public static final List<String> SYSTEM_ADMIN_PERMISSIONS = split("""
            user:read, user:create, user:update, user:export, user:import, role:read, role:create, role:update,
            role:delete, user_role:read, user_role:update, user_role:delete, user_role:export""");

    /** 기본 역할 */
    public static final List<RoleDefinition> ROLES = List.of(
            new RoleDefinition(Roles.LEARNER, "학습자",
                    "차수 조회, 수강 신청, 진도, 과제, 시험, 설문 학습 활동, 공지 조회", split("""
                    class:read, lesson:read, enrollment:read, enrollment:create, enrollment:delete, progress:read,
                    progress:update, assignment:read, submission:read, submission:create, submission:update,
                    exam:read, exam_attempt:read, exam_attempt:create, exam_attempt:update, exam_attempt:submit,
                    survey:read, survey_response:create, notice:read, notice_read:create""")),
            new RoleDefinition(Roles.SYSTEM_ADMIN, "시스템 관리자",
                    "사용자, 역할, 권한 관리 전용", SYSTEM_ADMIN_PERMISSIONS),
            new RoleDefinition(Roles.COURSE_DEVELOPER, "과정 개발자",
                    "과정 개발 프로젝트 및 개발 커리큘럼 설계", split("""
                    dev_project:read, dev_project:create, dev_project:update, dev_project:submit,
                    dev_curriculum:read, dev_curriculum:create, dev_curriculum:update, dev_curriculum:delete,
                    dev_curriculum:import, course:read""")),
            new RoleDefinition(Roles.COURSE_DEV_MANAGER, "과정 개발 관리자",
                    "개발 프로젝트 검수 승인, 반려, 담당자 지정 및 과정 등록", split("""
                    dev_project:read, dev_project:create, dev_project:approve, dev_project:reject,
                    dev_project:assign, dev_project:delete, dev_curriculum:read, dev_curriculum:export,
                    course:read, course:update, course:publish, course:deprecate, course:export""")),
            new RoleDefinition(Roles.COURSE_MANAGER, "과정 총괄 관리자",
                    "차수 개설, 운영자와 강사 지정, 전체 차수의 현황 조회와 추출", split("""
                    class:read, class:create, class:assign, class:export, course:read, lesson:read,
                    enrollment:read, enrollment:export, progress:read, progress:export, assignment:read,
                    submission:read, submission:export, exam:read, exam_attempt:read, exam_attempt:export,
                    exam_answer:read, exam_answer:export""")),
            new RoleDefinition(Roles.COURSE_OPERATOR, "과정 운영자",
                    "담당 차수의 운영, 수강 신청 관리, 평가, 공지, 설문 관리", split("""
                    class:read, class:update, class:open, class:close, class:export, lesson:read, lesson:create,
                    lesson:update, lesson:delete, lesson:import, enrollment:read, enrollment:approve,
                    enrollment:reject, enrollment:cancel, enrollment:export, progress:read, progress:export,
                    assignment:read, assignment:create, assignment:update, assignment:delete, submission:read,
                    submission:export, exam:read, exam:create, exam:update, exam:delete, exam_attempt:read,
                    exam_attempt:export, exam_answer:read, exam_answer:export, notice:read, notice:create,
                    notice:update, notice:delete, notice:publish, notice:archive, notice_read:create, survey:read,
                    survey:create, survey:update, survey:delete, survey_response:read, survey_response:export""")),
            new RoleDefinition(Roles.COURSE_INSTRUCTOR, "강사",
                    "담당 차수와 수강 현황 조회, 과제/서술형 채점, 성적 추출, 공지 조회", split("""
                    class:read, lesson:read, enrollment:read, progress:read, progress:export, assignment:read,
                    submission:read, submission:grade, submission:export, exam:read, exam_attempt:read,
                    exam_attempt:export, exam_answer:read, exam_answer:grade, exam_answer:export, notice:read,
                    notice_read:create""")),
            new RoleDefinition(Roles.NOTICE_MANAGER, "공지 관리자",
                    "전체 및 차수 공지 작성, 삭제, 게시, 보관", split("""
                    notice:read, notice:create, notice:update, notice:delete, notice:publish, notice:archive""")),
            new RoleDefinition(Roles.SURVEY_MANAGER, "설문 관리자",
                    "설문 등록, 수정 및 익명 집계 조회, 추출", split("""
                    survey:read, survey:create, survey:update, survey:delete, survey_response:read,
                    survey_response:export""")));

    private PermissionCatalog() {
    }

    private static List<String> permissions(String resource, String actions) {
        return split(actions).stream().map(action -> resource + ":" + action).toList();
    }

    private static List<String> split(String text) {
        return List.of(text.trim().split("\\s*,\\s*"));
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
