package com.example.lms.classes.service.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 담당자 지정 요청. 두 목록으로 차수의 담당자를 전체 교체한다. */
@Data
@NoArgsConstructor
@Schema(description = "담당자 지정 요청. 두 목록으로 차수의 담당자를 전체 교체한다")
public class ClassAssignRequest {

    @NotNull
    @Schema(description = "운영자로 지정할 사용자의 ID 목록. 과정 운영자 역할(`COURSE_OPERATOR`)을 가진 활성 사용자여야 하며 중복될 수 없다. 빈 목록이면 운영자를 모두 해제한다")
    private List<UUID> operatorIds;

    @NotNull
    @Schema(description = "강사로 지정할 사용자의 ID 목록. 강사 역할(`COURSE_INSTRUCTOR`)을 가진 활성 사용자여야 하며 중복될 수 없다. 빈 목록이면 강사를 모두 해제한다")
    private List<UUID> instructorIds;
}
