package com.example.lms.learning.event;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.example.lms.classes.common.ClassCreatedEvent;
import com.example.lms.learning.service.AssignmentService;
import com.example.lms.learning.service.ExamService;

import lombok.RequiredArgsConstructor;

/**
 * 차수가 개설되면 과정의 과제와 시험(문항 포함)을 그 차수로 복제하게 한다. 차수를 개설한 요청의 트랜잭션 안에서, 요청한 사용자 그대로 실행된다.
 *
 * <p>같은 이벤트를 받는 다른 모듈의 리스너와 클래스 이름이 같으므로 빈의 이름을 따로 정한다.
 */
@Component("learningClassCreatedEventListener")
@RequiredArgsConstructor
public class ClassCreatedEventListener {

    private final AssignmentService assignmentService;
    private final ExamService examService;

    @EventListener
    public void onClassCreated(ClassCreatedEvent event) {
        assignmentService.copyFromCourse(event.getClassId(), event.getCourseId());
        examService.copyFromCourse(event.getClassId(), event.getCourseId());
    }
}
