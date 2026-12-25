package com.example.lms.classes.service;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.dto.ClassStaffRole;

import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 다른 모듈이 차수의 담당자에 대해 묻는 판단에 답한다. 권한을 확인하지 않으며 누구에 대해 묻는지는 묻는 쪽이 넘긴다.
 */
@Component
@Validated
@RequiredArgsConstructor
public class ClassChecker {

    private final ClassMapper mapper;

    /**
     * 이 사용자가 이 차수의 운영자로 지정되어 있는가. 다른 모듈이 담당 범위를 판단할 때 쓴다. 차수의 담당자가 어떻게 저장되어
     * 있는지는 차수 모듈만 안다. 판단만 답하며, 아닐 때 어떻게 응답할지는 묻는 쪽이 정한다. 차수가 없을 때도 false이다.
     */
    @Transactional(readOnly = true)
    public boolean isOperator(@NotNull UUID classId, @NotNull UUID userId) {
        return mapper.existsStaff(classId, userId, ClassStaffRole.OPERATOR);
    }

    /** 이 사용자가 이 차수의 강사로 지정되어 있는가. 쓰는 방법은 {@link #isOperator}와 같다. */
    @Transactional(readOnly = true)
    public boolean isInstructor(@NotNull UUID classId, @NotNull UUID userId) {
        return mapper.existsStaff(classId, userId, ClassStaffRole.INSTRUCTOR);
    }

    /** 이 사용자가 이 차수의 담당자(운영자 또는 강사)로 지정되어 있는가. 쓰는 방법은 {@link #isOperator}와 같다. */
    @Transactional(readOnly = true)
    public boolean isStaff(@NotNull UUID classId, @NotNull UUID userId) {
        return mapper.existsStaff(classId, userId, ClassStaffRole.OPERATOR)
                || mapper.existsStaff(classId, userId, ClassStaffRole.INSTRUCTOR);
    }
}
