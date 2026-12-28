package com.example.lms.completion.policy;

import java.math.BigDecimal;

import com.example.lms.course.repository.dto.CourseType;

/**
 * 과정 종류에 해당하는 수료 기준을 반환한다. 종류와 수료 기준의 대응은 여기 한 곳에만 있다. 과정 종류가 추가되면 이 switch가 컴파일되지
 * 않으므로 수료 기준을 빠뜨릴 수 없다.
 */
public final class CompletionPolicies {

    private CompletionPolicies() {
    }

    /**
     * @param courseType 차수의 과정 종류
     * @param minProgressRate 차수의 수료 최소 진도율. 차수마다 다른 값이므로 받아서 수료 기준에 넣는다
     */
    public static CompletionPolicy of(CourseType courseType, BigDecimal minProgressRate) {
        return switch (courseType) {
            case GENERAL -> new GeneralCompletionPolicy(minProgressRate);
            case MANDATORY -> new MandatoryCompletionPolicy();
            case CERTIFICATION -> new CertificationCompletionPolicy(minProgressRate);
        };
    }
}
