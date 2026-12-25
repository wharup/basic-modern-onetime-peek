package com.example.lms.completion.event;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.example.lms.classes.common.LearningActivityEvent;
import com.example.lms.completion.service.CompletionService;
import com.example.lms.security.SystemContextUtil;

import lombok.RequiredArgsConstructor;

/**
 * 학습 활동이 저장되면 그 수강 건의 수료를 판정하게 한다. 활동을 저장한 요청의 트랜잭션 안에서 실행되며, 요청한 사용자의 권한이 아니라 SYSTEM
 * 주체로 실행한다.
 */
@Component
@RequiredArgsConstructor
public class LearningActivityEventListener {

    private final CompletionService completionService;

    @EventListener
    public void onLearningActivity(LearningActivityEvent event) {
        SystemContextUtil.runAsSystem(() -> completionService.judge(event.getEnrollmentId()));
    }
}
