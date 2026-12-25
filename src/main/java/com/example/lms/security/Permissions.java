package com.example.lms.security;

import java.util.List;

/**
 * 권한 코드(resource:action). API 정의서 6.3의 표와 같은 순서로 적는다. {@code @RequirePermission}과 기본 역할의 권한 부여에는
 * 문자열 대신 이 상수를 쓴다. 상수의 이름은 권한 코드를 대문자로 적고 {@code :}을 {@code _}로 변경한 것이다.
 *
 * <p>권한 코드는 시스템 전체가 함께 쓰는 말이어서 모듈마다 두지 않고 여기 한 곳에 둔다. 역할 코드({@link Roles})도 같다.
 */
public final class Permissions {

    // 과정 개발 프로젝트(dev_project)
    public static final String DEV_PROJECT_READ = "dev_project:read";
    public static final String DEV_PROJECT_CREATE = "dev_project:create";
    public static final String DEV_PROJECT_UPDATE = "dev_project:update";
    public static final String DEV_PROJECT_DELETE = "dev_project:delete";
    public static final String DEV_PROJECT_SUBMIT = "dev_project:submit";
    public static final String DEV_PROJECT_APPROVE = "dev_project:approve";
    public static final String DEV_PROJECT_REJECT = "dev_project:reject";
    public static final String DEV_PROJECT_ASSIGN = "dev_project:assign";

    // 개발 커리큘럼(dev_curriculum)
    public static final String DEV_CURRICULUM_READ = "dev_curriculum:read";
    public static final String DEV_CURRICULUM_CREATE = "dev_curriculum:create";
    public static final String DEV_CURRICULUM_UPDATE = "dev_curriculum:update";
    public static final String DEV_CURRICULUM_DELETE = "dev_curriculum:delete";
    public static final String DEV_CURRICULUM_EXPORT = "dev_curriculum:export";
    public static final String DEV_CURRICULUM_IMPORT = "dev_curriculum:import";

    // 과정(course)
    public static final String COURSE_READ = "course:read";
    public static final String COURSE_UPDATE = "course:update";
    public static final String COURSE_EXPORT = "course:export";
    public static final String COURSE_PUBLISH = "course:publish";
    public static final String COURSE_DEPRECATE = "course:deprecate";

    // 차수(class)
    public static final String CLASS_READ = "class:read";
    public static final String CLASS_CREATE = "class:create";
    public static final String CLASS_UPDATE = "class:update";
    public static final String CLASS_EXPORT = "class:export";
    /** 담당자(운영자, 강사) 지정 */
    public static final String CLASS_ASSIGN = "class:assign";
    public static final String CLASS_OPEN = "class:open";
    public static final String CLASS_CLOSE = "class:close";

    // 차시(lesson)
    public static final String LESSON_READ = "lesson:read";
    public static final String LESSON_CREATE = "lesson:create";
    public static final String LESSON_UPDATE = "lesson:update";
    public static final String LESSON_DELETE = "lesson:delete";
    public static final String LESSON_IMPORT = "lesson:import";

    // 수강(enrollment)
    public static final String ENROLLMENT_READ = "enrollment:read";
    /** 수강 신청 */
    public static final String ENROLLMENT_CREATE = "enrollment:create";
    /** 본인의 신청, 대기 취소 */
    public static final String ENROLLMENT_DELETE = "enrollment:delete";
    public static final String ENROLLMENT_EXPORT = "enrollment:export";
    public static final String ENROLLMENT_APPROVE = "enrollment:approve";
    public static final String ENROLLMENT_REJECT = "enrollment:reject";
    /** 운영자의 강제 취소 */
    public static final String ENROLLMENT_CANCEL = "enrollment:cancel";

    // 진도(progress)
    public static final String PROGRESS_READ = "progress:read";
    public static final String PROGRESS_UPDATE = "progress:update";
    public static final String PROGRESS_EXPORT = "progress:export";

    // 과제(assignment)
    public static final String ASSIGNMENT_READ = "assignment:read";
    public static final String ASSIGNMENT_CREATE = "assignment:create";
    public static final String ASSIGNMENT_UPDATE = "assignment:update";
    public static final String ASSIGNMENT_DELETE = "assignment:delete";

    // 제출물(submission)
    public static final String SUBMISSION_READ = "submission:read";
    /** 제출 */
    public static final String SUBMISSION_CREATE = "submission:create";
    /** 재제출 */
    public static final String SUBMISSION_UPDATE = "submission:update";
    public static final String SUBMISSION_EXPORT = "submission:export";
    /** 채점과 반려 */
    public static final String SUBMISSION_GRADE = "submission:grade";

    // 시험(exam)
    public static final String EXAM_READ = "exam:read";
    public static final String EXAM_CREATE = "exam:create";
    public static final String EXAM_UPDATE = "exam:update";
    public static final String EXAM_DELETE = "exam:delete";

    // 응시(exam_attempt)
    public static final String EXAM_ATTEMPT_READ = "exam_attempt:read";
    /** 응시 시작 */
    public static final String EXAM_ATTEMPT_CREATE = "exam_attempt:create";
    /** 답안 임시 저장 */
    public static final String EXAM_ATTEMPT_UPDATE = "exam_attempt:update";
    public static final String EXAM_ATTEMPT_EXPORT = "exam_attempt:export";
    public static final String EXAM_ATTEMPT_SUBMIT = "exam_attempt:submit";

    // 시험 답안(exam_answer)
    public static final String EXAM_ANSWER_READ = "exam_answer:read";
    public static final String EXAM_ANSWER_EXPORT = "exam_answer:export";
    /** 서술형 채점 */
    public static final String EXAM_ANSWER_GRADE = "exam_answer:grade";

    // 설문(survey)
    public static final String SURVEY_READ = "survey:read";
    public static final String SURVEY_CREATE = "survey:create";
    public static final String SURVEY_UPDATE = "survey:update";
    public static final String SURVEY_DELETE = "survey:delete";

    // 설문 응답(survey_response)
    /** 응답 집계의 조회 */
    public static final String SURVEY_RESPONSE_READ = "survey_response:read";
    /** 응답 제출 */
    public static final String SURVEY_RESPONSE_CREATE = "survey_response:create";
    /** 응답 집계의 추출 */
    public static final String SURVEY_RESPONSE_EXPORT = "survey_response:export";

    // 공지(notice)
    public static final String NOTICE_READ = "notice:read";
    public static final String NOTICE_CREATE = "notice:create";
    public static final String NOTICE_UPDATE = "notice:update";
    public static final String NOTICE_DELETE = "notice:delete";
    public static final String NOTICE_PUBLISH = "notice:publish";
    public static final String NOTICE_ARCHIVE = "notice:archive";

    // 공지의 읽음 기록(notice_read)
    /** 읽음 처리. 리소스가 공지가 아니라 읽음 기록(notice_read)이다. */
    public static final String NOTICE_READ_CREATE = "notice_read:create";

    // 사용자(user)
    public static final String USER_READ = "user:read";
    public static final String USER_CREATE = "user:create";
    public static final String USER_UPDATE = "user:update";
    public static final String USER_EXPORT = "user:export";
    public static final String USER_IMPORT = "user:import";

    // 역할(role)
    public static final String ROLE_READ = "role:read";
    public static final String ROLE_CREATE = "role:create";
    public static final String ROLE_UPDATE = "role:update";
    public static final String ROLE_DELETE = "role:delete";

    // 사용자의 역할(user_role)
    public static final String USER_ROLE_READ = "user_role:read";
    public static final String USER_ROLE_UPDATE = "user_role:update";
    public static final String USER_ROLE_DELETE = "user_role:delete";
    public static final String USER_ROLE_EXPORT = "user_role:export";

    /** 권한 전체. 시드는 이 목록으로 권한을 저장한다. 상수를 추가하면 이 목록에도 추가한다. */
    public static final List<String> ALL = List.of(
            DEV_PROJECT_READ, DEV_PROJECT_CREATE, DEV_PROJECT_UPDATE, DEV_PROJECT_DELETE, DEV_PROJECT_SUBMIT,
            DEV_PROJECT_APPROVE, DEV_PROJECT_REJECT, DEV_PROJECT_ASSIGN,
            DEV_CURRICULUM_READ, DEV_CURRICULUM_CREATE, DEV_CURRICULUM_UPDATE, DEV_CURRICULUM_DELETE,
            DEV_CURRICULUM_EXPORT, DEV_CURRICULUM_IMPORT,
            COURSE_READ, COURSE_UPDATE, COURSE_EXPORT, COURSE_PUBLISH, COURSE_DEPRECATE,
            CLASS_READ, CLASS_CREATE, CLASS_UPDATE, CLASS_EXPORT, CLASS_ASSIGN, CLASS_OPEN, CLASS_CLOSE,
            LESSON_READ, LESSON_CREATE, LESSON_UPDATE, LESSON_DELETE, LESSON_IMPORT,
            ENROLLMENT_READ, ENROLLMENT_CREATE, ENROLLMENT_DELETE, ENROLLMENT_EXPORT, ENROLLMENT_APPROVE,
            ENROLLMENT_REJECT, ENROLLMENT_CANCEL,
            PROGRESS_READ, PROGRESS_UPDATE, PROGRESS_EXPORT,
            ASSIGNMENT_READ, ASSIGNMENT_CREATE, ASSIGNMENT_UPDATE, ASSIGNMENT_DELETE,
            SUBMISSION_READ, SUBMISSION_CREATE, SUBMISSION_UPDATE, SUBMISSION_EXPORT, SUBMISSION_GRADE,
            EXAM_READ, EXAM_CREATE, EXAM_UPDATE, EXAM_DELETE,
            EXAM_ATTEMPT_READ, EXAM_ATTEMPT_CREATE, EXAM_ATTEMPT_UPDATE, EXAM_ATTEMPT_EXPORT, EXAM_ATTEMPT_SUBMIT,
            EXAM_ANSWER_READ, EXAM_ANSWER_EXPORT, EXAM_ANSWER_GRADE,
            SURVEY_READ, SURVEY_CREATE, SURVEY_UPDATE, SURVEY_DELETE,
            SURVEY_RESPONSE_READ, SURVEY_RESPONSE_CREATE, SURVEY_RESPONSE_EXPORT,
            NOTICE_READ, NOTICE_CREATE, NOTICE_UPDATE, NOTICE_DELETE, NOTICE_PUBLISH, NOTICE_ARCHIVE,
            NOTICE_READ_CREATE,
            USER_READ, USER_CREATE, USER_UPDATE, USER_EXPORT, USER_IMPORT,
            ROLE_READ, ROLE_CREATE, ROLE_UPDATE, ROLE_DELETE,
            USER_ROLE_READ, USER_ROLE_UPDATE, USER_ROLE_DELETE, USER_ROLE_EXPORT);

    private Permissions() {
    }
}
