package com.example.lms.classes.service.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 담당자 지정의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "차수의 담당자")
public class ClassAssigneesResponse {

    @Schema(description = "차수 ID")
    private UUID classId;

    @Schema(description = "운영자 목록. 없으면 빈 목록이다")
    private List<Assignee> operators;

    @Schema(description = "강사 목록. 없으면 빈 목록이다")
    private List<Assignee> instructors;

    @Data
    @NoArgsConstructor
    @Schema(description = "지정된 담당자")
    public static class Assignee {

        @Schema(description = "사용자 ID")
        private UUID userId;

        @Schema(description = "이름", example = "홍길동")
        private String name;

        @Schema(description = "이메일", example = "hong@example.com")
        private String email;
    }
}
