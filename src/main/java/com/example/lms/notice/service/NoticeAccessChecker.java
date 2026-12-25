package com.example.lms.notice.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.lms.classes.service.ClassChecker;
import com.example.lms.notice.repository.dto.NoticeEntity;
import com.example.lms.security.Roles;
import com.example.lms.security.UserContextUtil;

import lombok.RequiredArgsConstructor;

/**
 * 공지의 데이터 접근 판단. 현재 사용자가 이 공지를 다룰 수 있는가를 답한다. 공지 관리자는 모든 공지를(전체
 * 범위), 운영자는 운영하는 차수의 공지를(담당 범위) 다룬다. 운영자는 전체 공지(차수가 null)를 다룰 수 없다.
 *
 * <p>
 * 판단만 하고 boolean을 반환한다. 다룰 수 없을 때의 응답(404, 403)은 묻는 Service의 본문이 정한다. 운영자인지는
 * {@link ClassChecker}에 물어야 하므로 빈이다. 이 기능을 쓸 수 있는가(권한)는 {@code @RequirePermission}이 따로 확인한다.
 */
@Component
@RequiredArgsConstructor
public class NoticeAccessChecker {

    private final ClassChecker classChecker;

    /** 모든 공지를 다루는 전체 범위인가. 목록 조회가 조회 조건을 한정할지 정할 때도 묻는다. */
    public boolean isNoticeManager() {
        return UserContextUtil.getCurrentUser().hasRole(Roles.NOTICE_MANAGER);
    }

    /** 이 공지를 읽을 수 있는가. 공지는 읽을 수 있는 범위와 수정할 수 있는 범위가 같다. */
    public boolean canRead(NoticeEntity notice) {
        return isInScope(notice.getClassId());
    }

    /** 이 공지를 수정할 수 있는가. 수정, 게시, 보관이 묻는다. */
    public boolean canWrite(NoticeEntity notice) {
        return isInScope(notice.getClassId());
    }

    /** 이 대상(전체는 null, 차수는 차수 ID)에 공지를 작성할 수 있는가. 아직 공지가 없으므로 공지가 아니라 작성할 대상으로 묻는다. */
    public boolean canCreate(UUID classId) {
        return isInScope(classId);
    }

    /** 공지 관리자이거나 그 차수의 운영자인가. 공지 관리자면 차수의 담당자인지 묻지 않는다. */
    private boolean isInScope(UUID classId) {
        if (isNoticeManager()) {
            return true;
        }
        if (classId == null) {
            return false;
        }
        return classChecker.isOperator(classId, UserContextUtil.getCurrentUserId());
    }
}
