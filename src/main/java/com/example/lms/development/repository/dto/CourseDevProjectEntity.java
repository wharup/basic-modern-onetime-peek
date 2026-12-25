package com.example.lms.development.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 과정 개발 프로젝트 (course_dev_project). 프로젝트마다 하나인 개발과정(dev_course)의 값을 조회할 때 함께 담는다 */
@Getter
@Setter
public class CourseDevProjectEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 프로젝트명 */
    private String title;

    /** 개정 대상 과정. NULL이면 신규 개발 */
    private UUID targetCourseId;

    /** 담당 과정 개발자. 담당 범위의 기준이다 */
    private UUID courseDeveloperId;

    /** 지정된 검수자 */
    private UUID reviewerId;

    /** DRAFT, DEVELOPING, REVIEWING, APPROVED, REJECTED */
    private DevProjectStatus status = DevProjectStatus.DRAFT;

    /** 최근 반려 사유. 다시 검수를 요청하면 비운다 */
    private String rejectReason;

    /** 최근 검수 요청 일시 */
    private Instant submittedAt;

    /** 최근 승인, 반려 일시 */
    private Instant reviewedAt;

    /** 생성자 */
    private UUID createdBy;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();

    // 아래의 값은 테이블의 컬럼이 아니다. 조회할 때 조인으로 채우며 저장에는 쓰지 않는다.

    /** 개발과정 */
    private UUID devCourseId;

    /** 과정 코드 */
    private String courseCode;

    /** 과정명 */
    private String courseTitle;

    /** 교육 목표 */
    private String courseObjective;

    /** 과정 설명 */
    private String courseDescription;

    /** 과정 개발자의 이름. 지정되지 않았으면 null */
    private String courseDeveloperName;

    /** 검수자의 이름. 지정되지 않았으면 null */
    private String reviewerName;

    /** 이 프로젝트로 등록한 과정. 등록하지 않았으면 null */
    private UUID publishedCourseId;

    // 상태를 묻는 메서드이다.

    public boolean isDeveloping() {
        return getStatus() == DevProjectStatus.DEVELOPING;
    }

    public boolean isReviewing() {
        return getStatus() == DevProjectStatus.REVIEWING;
    }

    public boolean isApproved() {
        return getStatus() == DevProjectStatus.APPROVED;
    }

    public boolean isRejected() {
        return getStatus() == DevProjectStatus.REJECTED;
    }

    /** 검수 중이거나 승인되어 프로젝트와 개발 커리큘럼을 변경할 수 없는 상태인가. */
    public boolean isLocked() {
        return isReviewing() || isApproved();
    }
}
