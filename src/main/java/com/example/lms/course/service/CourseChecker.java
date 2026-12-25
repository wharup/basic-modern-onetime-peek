package com.example.lms.course.service;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.course.repository.CourseMapper;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 다른 모듈이 과정에 대해 묻는 판단에 답한다. 권한을 확인하지 않으며 무엇에 대해 묻는지는 묻는 쪽이 넘긴다.
 */
@Component
@Validated
@RequiredArgsConstructor
public class CourseChecker {

    private final CourseMapper mapper;

    /** 이 코드를 쓰는 과정이 있는가. 버전과 상태를 구분하지 않는다. development가 신규 프로젝트의 과정 코드가 중복되는지 확인할 때 묻는다. */
    @Transactional(readOnly = true)
    public boolean isCodeUsed(@NotBlank String code) {
        return mapper.existsByCode(code);
    }

    /** 이 개발 프로젝트로 등록한 과정이 있는가. */
    @Transactional(readOnly = true)
    public boolean isPublished(@NotNull UUID courseDevProjectId) {
        return mapper.existsBySourceProjectId(courseDevProjectId);
    }
}
