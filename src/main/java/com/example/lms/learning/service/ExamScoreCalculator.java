package com.example.lms.learning.service;

import java.time.Duration;
import java.time.Instant;

import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.learning.repository.dto.ExamEntity;
import com.example.lms.learning.repository.dto.ExamQuestionEntity;

/**
 * 시험의 자동 채점과 점수 계산. 응시의 종료 시각과 제출 시각도 계산한다. 저장된 값을 읽고 쓰는 일은 {@link ExamAttemptService}가
 * 한다. 빈이 아니며 static 메서드로 쓴다.
 */
public final class ExamScoreCalculator {

    private ExamScoreCalculator() {
    }

    /** 응시의 종료 시각. 시작 시각에 제한 시간을 더한 시각과 시험의 응시 종료 일시 가운데 빠른 쪽이다. */
    public static Instant toExpiresAt(ExamEntity exam, Instant startedAt) {
        return earlier(startedAt.plus(Duration.ofMinutes(exam.getTimeLimitMin())), exam.getCloseAt());
    }

    /** 응시의 제출 시각. 종료 시각이 지난 뒤에 제출되면 종료 시각이다. */
    public static Instant toSubmittedAt(Instant now, Instant expiresAt) {
        return earlier(now, expiresAt);
    }

    private static Instant earlier(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }

    /**
     * 객관식과 단답형의 답안이 정답인가. 객관식은 선택지 번호를 숫자로 비교하므로 {@code "01"}과 {@code "1"}은 같다. 숫자가
     * 아닌 답안은 오답이다. 단답형은 앞뒤 공백을 제거하고 대소문자를 구분하지 않는다. 답하지 않았으면(null) false이다.
     */
    public static boolean isCorrect(ExamQuestionEntity question, String answerText) {
        if (answerText == null) {
            return false;
        }
        if (question.getType() == QuestionType.MULTIPLE) {
            Integer choiceNo = toChoiceNo(answerText);
            return choiceNo != null && choiceNo.equals(toChoiceNo(question.getAnswer()));
        }
        return answerText.trim().equalsIgnoreCase(question.getAnswer().trim());
    }

    /** 숫자가 아니면 null이다. 답안의 형식은 저장할 때 검사하지만, 잘못 저장된 답안이 있어도 채점은 끝나야 한다. */
    private static Integer toChoiceNo(String text) {
        try {
            return Integer.valueOf(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 획득한 점수를 총 배점에 대한 백분율(0~100)로 변환한다. 소수점 아래는 버린다. 문항이 없으면 0이다. */
    public static int toScore(int earnedPoints, int totalPoints) {
        return totalPoints == 0 ? 0 : earnedPoints * 100 / totalPoints;
    }
}
