package com.example.lms.learning.service;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.learning.repository.AssignmentMapper;

import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 다른 모듈이 과제에 대해 묻는 판단에 답한다. 권한을 확인하지 않으며 어느 수강 건에 대해 묻는지는 묻는 쪽이 넘긴다.
 */
@Component
@Validated
@RequiredArgsConstructor
public class AssignmentChecker {

    private final AssignmentMapper mapper;

    /** 수료 조건 가운데 과제를 충족하는가. 차수의 필수 과제를 모두 제출했으면 true이다. 반려된 제출은 제외하며, 필수 과제가 없으면 true이다. */
    @Transactional(readOnly = true)
    public boolean isRequiredAllSubmitted(@NotNull UUID enrollmentId) {
        return !mapper.existsRequiredNotSubmitted(enrollmentId);
    }
}
