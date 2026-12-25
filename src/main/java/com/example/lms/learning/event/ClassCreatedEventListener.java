package com.example.lms.learning.event;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.example.lms.classes.common.ClassCreatedEvent;
import com.example.lms.learning.service.AssignmentService;

import lombok.RequiredArgsConstructor;

/** 차수가 개설되면 과정의 표준 구성 가운데 이 모듈의 것을 그 차수로 복제한다. 차수를 개설한 요청의 트랜잭션과 사용자로 실행된다. */
@Component
@RequiredArgsConstructor
public class ClassCreatedEventListener {

    private final AssignmentService assignmentService;

    @EventListener
    public void handle(ClassCreatedEvent event) {
        assignmentService.copyFromCourse(event.getClassId(), event.getCourseId());
    }
}
