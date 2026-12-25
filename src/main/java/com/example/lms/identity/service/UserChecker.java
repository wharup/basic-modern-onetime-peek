package com.example.lms.identity.service;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.identity.repository.UserMapper;

import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 다른 모듈이 사용자에 대해 묻는 판단에 답한다. 권한을 확인하지 않으며 누구에 대해 묻는지는 묻는 쪽이 넘긴다.
 */
@Component
@Validated
@RequiredArgsConstructor
public class UserChecker {

    private final UserMapper mapper;

    /**
     * 이 역할이 필요한 담당자로 지정할 수 있는 사용자인가. 활성 사용자이고 그 역할을 가졌으면 true이다. 다른 모듈이 담당자를 지정할 때
     * 묻는다. 판단만 답하며, 아닐 때 어떻게 응답할지는 묻는 쪽이 정한다. 사용자가 없을 때도 false이다.
     */
    @Transactional(readOnly = true)
    public boolean isAssignable(@NotNull UUID userId, @NotNull String roleCode) {
        return mapper.existsActiveByRole(userId, roleCode);
    }
}
