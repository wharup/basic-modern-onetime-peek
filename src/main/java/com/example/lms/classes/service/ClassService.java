package com.example.lms.classes.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.common.ClassPermissions;
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.security.RequirePermission;

import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 차수. 지금은 다른 모듈이 담당 범위를 판단할 때 묻는 메서드만 있다. 사용자가 차수의 운영자로 지정되어 있는지를 답하며,
 * 담당자가 어떻게 저장되어 있는지는 차수 모듈만 안다. 운영자와 강사는 차수마다 여러 명일 수 있다. 차수 자체를 조회하는 API는
 * 아직 없다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ClassService {

    private final ClassMapper classMapper;

    /**
     * 이 사용자가 이 차수의 운영자로 지정되어 있는가. 다른 모듈이 담당 범위를 판단할 때 쓴다. 차수의 담당자가 어떻게 저장되어
     * 있는지는 차수 모듈만 안다. 판단만 답하며, 아닐 때 어떻게 응답할지는 묻는 쪽이 정한다. 차수가 없을 때도 false이다.
     */
    @RequirePermission(ClassPermissions.READ)
    @Transactional(readOnly = true)
    public boolean isOperator(@NotNull UUID classId, @NotNull UUID userId) {
        return classMapper.existsStaff(classId, userId, ClassStaffRole.OPERATOR);
    }
}
