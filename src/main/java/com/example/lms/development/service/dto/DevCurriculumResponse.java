package com.example.lms.development.service.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 커리큘럼 전체 응답. 네 목록 모두 정렬 순서대로이고 항목이 없으면 빈 목록이다. */
@Data
@NoArgsConstructor
@Schema(description = "개발 커리큘럼. 네 목록 모두 정렬 순서대로이다")
public class DevCurriculumResponse {

    @Schema(description = "개발 차시")
    private List<DevLessonResponse> lessons;

    @Schema(description = "개발 과제")
    private List<DevAssignmentResponse> assignments;

    @Schema(description = "개발 시험. 시험마다 문항을 포함한다")
    private List<DevExamResponse> exams;

    @Schema(description = "개발 설문. 설문마다 문항을 포함한다")
    private List<DevSurveyResponse> surveys;
}
