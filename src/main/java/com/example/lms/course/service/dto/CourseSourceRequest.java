package com.example.lms.course.service.dto;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.repository.dto.SurveyQuestionType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 과정으로 등록할 내용. API의 요청이 아니라 development 모듈이 승인된 프로젝트의 개발과정과 개발 커리큘럼을 담아
 * {@code CourseService.publish}에 넘긴다. 항목의 값은 개발 커리큘럼에 등록할 때 검증되었으므로 다시 검증하지 않는다.
 */
@Data
@NoArgsConstructor
public class CourseSourceRequest {

    /** 등록하는 개발 프로젝트 */
    @NotNull
    private UUID courseDevProjectId;

    /** 개정 대상 과정. null이면 신규 과정이다 */
    private UUID targetCourseId;

    @NotBlank
    @Size(max = 50)
    private String code;

    @NotBlank
    @Size(max = 200)
    private String title;

    @Size(max = 5000)
    private String objective;

    @Size(max = 10000)
    private String description;

    @NotNull
    private List<Lesson> lessons = new ArrayList<>();

    @NotNull
    private List<Assignment> assignments = new ArrayList<>();

    @NotNull
    private List<Exam> exams = new ArrayList<>();

    @NotNull
    private List<Survey> surveys = new ArrayList<>();

    @Data
    @NoArgsConstructor
    public static class Lesson {

        private String title;

        private int sortOrder;

        private int durationSec;

        private String contentUrl;
    }

    @Data
    @NoArgsConstructor
    public static class Assignment {

        private String title;

        private String description;

        private int maxScore;

        private boolean required;

        private int sortOrder;
    }

    @Data
    @NoArgsConstructor
    public static class Exam {

        private String title;

        private int timeLimitMin;

        private int passScore;

        private int maxAttempts;

        private boolean required;

        private int sortOrder;

        private List<ExamQuestion> questions = new ArrayList<>();
    }

    @Data
    @NoArgsConstructor
    public static class ExamQuestion {

        private QuestionType type;

        private String question;

        /** 선택지. MULTIPLE이 아니면 null */
        private List<String> choices;

        private String answer;

        private int points;

        private int sortOrder;
    }

    @Data
    @NoArgsConstructor
    public static class Survey {

        private String title;

        private boolean required;

        private int sortOrder;

        private List<SurveyQuestion> questions = new ArrayList<>();
    }

    @Data
    @NoArgsConstructor
    public static class SurveyQuestion {

        private SurveyQuestionType type;

        private String question;

        /** 선택지. CHOICE가 아니면 null */
        private List<String> choices;

        private int sortOrder;
    }
}
