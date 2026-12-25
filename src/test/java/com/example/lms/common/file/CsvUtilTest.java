package com.example.lms.common.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.util.JsonUtil;

class CsvUtilTest {

    // ---------- 추출 ----------

    @Test
    void 추출한_파일을_다시_읽으면_같은_값이다() {
        //1. 쉼표, 따옴표, 줄바꿈이 있는 값과 빈 값을 추출
        ExportFile file = CsvUtil.toExportFile(null, "users", List.of("name", "memo", "score"),
                List.of(Arrays.asList("홍길동", "쉼표, 따옴표 \"안녕\"", 90), Arrays.asList("김철수", "첫 줄\n둘째 줄", null)));

        //2. 추출한 파일 다시 읽기
        List<Map<String, String>> rows = CsvUtil.read(upload(file.getFileName(), file.getContent()));

        //3. 파일 이름에 확장자가 있고, 값이 그대로이며 빈 값은 null이다
        assertThat(file.getFileName()).isEqualTo("users.csv");
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsEntry("name", "홍길동").containsEntry("memo", "쉼표, 따옴표 \"안녕\"")
                .containsEntry("score", "90");
        assertThat(rows.get(1)).containsEntry("memo", "첫 줄\n둘째 줄").containsEntry("score", null);
    }

    @Test
    void 수식으로_해석되는_값은_작은따옴표를_붙여_추출한다() {
        //1. 등호로 시작하는 문자열과 음수 추출
        ExportFile file = CsvUtil.toExportFile("csv", "data", List.of("text", "number"), List.of(List.of("=1+1", -5)));

        //2. 문자열에만 작은따옴표가 붙는다
        assertThat(new String(file.getContent(), StandardCharsets.UTF_8)).contains("'=1+1,-5");
    }

    @Test
    void csv가_아닌_형식을_요청하면_입력_오류를_반환한다() {
        assertThatThrownBy(() -> CsvUtil.toExportFile("xlsx", "data", List.of("a"), List.of()))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void 추출_건수가_상한을_넘으면_입력_오류를_반환한다() {
        //1. 상한보다 한 건 많은 행
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i <= ExportFile.MAX_ROWS; i++) {
            rows.add(List.of("v"));
        }

        //2. 추출하면 오류이다
        assertThatThrownBy(() -> CsvUtil.toExportFile(null, "data", List.of("a"), rows))
                .isInstanceOf(ApiException.class);
    }

    // ---------- 가져오기 ----------

    @Test
    void 가져오기_모드를_지정하지_않으면_검증만_한다() {
        assertThat(CsvUtil.toImportMode(null)).isEqualTo(ImportMode.VALIDATE);
        assertThat(CsvUtil.toImportMode("commit")).isEqualTo(ImportMode.COMMIT);
        assertThatThrownBy(() -> CsvUtil.toImportMode("save")).isInstanceOf(ApiException.class);
    }

    @Test
    void 가져오기_결과의_모드는_요청과_같은_값으로_응답한다() {
        //1. 요청의 값으로 모드를 정한 두 결과
        ImportResult validated = new ImportResult();
        validated.setMode(CsvUtil.toImportMode("validate"));
        ImportResult committed = new ImportResult();
        committed.setMode(CsvUtil.toImportMode("commit"));

        //2. JSON으로 변환하면 요청한 값과 같은 소문자이다
        assertThat(JsonUtil.toJson(validated)).contains("\"mode\":\"validate\"");
        assertThat(JsonUtil.toJson(committed)).contains("\"mode\":\"commit\"");
    }

    @Test
    void 빈_줄은_건너뛰고_값의_앞뒤_공백을_제거해_읽는다() {
        //1. 빈 줄과 공백이 있는 파일
        byte[] content = "email, name\r\n a@example.com , 홍길동 \r\n\r\nb@example.com,\r\n".getBytes(StandardCharsets.UTF_8);

        //2. 파일 읽기
        List<Map<String, String>> rows = CsvUtil.read(upload("users.csv", content));

        //3. 두 행이고 공백이 제거되어 있다
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsEntry("email", "a@example.com").containsEntry("name", "홍길동");
        assertThat(rows.get(1)).containsEntry("email", "b@example.com").containsEntry("name", null);
    }

    @Test
    void 파일이_없거나_csv가_아니거나_행이_상한을_넘으면_입력_오류를_반환한다() {
        //1. 상한보다 한 행 많은 파일
        StringBuilder text = new StringBuilder("email\n");
        for (int i = 0; i <= CsvUtil.MAX_IMPORT_ROWS; i++) {
            text.append("user").append(i).append("@example.com\n");
        }

        //2. 각각 오류이다
        assertThatThrownBy(() -> CsvUtil.read(null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> CsvUtil.read(upload("users.xlsx", new byte[] { 1 }))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> CsvUtil.read(upload("users.csv", text.toString().getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(ApiException.class);
    }

    private static MockMultipartFile upload(String fileName, byte[] content) {
        return new MockMultipartFile("file", fileName, "text/csv", content);
    }
}
