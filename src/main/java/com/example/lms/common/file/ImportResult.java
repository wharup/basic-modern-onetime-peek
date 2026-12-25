package com.example.lms.common.file;

import java.util.ArrayList;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 가져오기 API의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "가져오기 결과")
public class ImportResult {

    @Schema(description = "실행 모드")
    private ImportMode mode;

    @Schema(description = "파일의 행 수(열 이름 행 제외)")
    private int totalRows;

    @Schema(description = "오류가 없는 행 수")
    private int validRows;

    @Schema(description = "오류가 있는 행 수")
    private int errorRows;

    @Schema(description = "행별 오류")
    private List<RowError> errors = new ArrayList<>();

    @Schema(description = "생성 건수. 검증만 했으면 null")
    private Integer createdCount;

    @Data
    @NoArgsConstructor
    @Schema(description = "행의 오류")
    public static class RowError {

        @Schema(description = "행 번호. 열 이름 행 다음이 1")
        private int row;

        @Schema(description = "열 이름")
        private String field;

        @Schema(description = "사유")
        private String reason;
    }
}
