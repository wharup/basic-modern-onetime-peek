package com.example.lms.learning.service;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.learning.repository.ExamMapper;

import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 다른 모듈이 시험에 대해 묻는 판단에 답한다. 권한을 확인하지 않으며 어느 수강 건에 대해 묻는지는 묻는 쪽이 넘긴다.
 */
@Component
@Validated
@RequiredArgsConstructor
public class ExamChecker {

    private final ExamMapper mapper;

    /** 이 수강 건이 차수의 필수 시험에 모두 합격했는가. 시험마다 한 번이라도 합격했으면 되고 필수 시험이 없으면 true이다. */
    @Transactional(readOnly = true)
    public boolean isRequiredAllPassed(@NotNull UUID enrollmentId) {
        return !mapper.existsRequiredNotPassed(enrollmentId);
    }
}
