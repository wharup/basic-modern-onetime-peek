package com.example.lms.learning.event;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.example.lms.classes.common.ClassCreatedEvent;
import com.example.lms.learning.service.ExamService;

import lombok.RequiredArgsConstructor;

/** 차수가 개설되면 과정의 시험과 문항을 그 차수로 복제하게 한다. 차수를 개설한 요청의 트랜잭션 안에서, 요청한 사용자 그대로 실행된다. */
@Component
@RequiredArgsConstructor
public class ClassCreatedEventListener {

    private final ExamService examService;

    @EventListener
    public void onClassCreated(ClassCreatedEvent event) {
        examService.copyFromCourse(event.getClassId(), event.getCourseId());
    }
}
