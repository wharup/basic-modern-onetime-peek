package com.example.lms.common.file;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.multipart.MultipartFile;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;

/**
 * csv 파일의 쓰기와 읽기. 추출과 가져오기 API가 함께 쓴다. xlsx는 지원하지 않는다.
 *
 * <p>추출: Service가 조회한 행을 {@link #toExportFile}에 넘겨 {@link ExportFile}을 반환한다. 형식과 상한을 함께 검사한다.
 * 가져오기: Service가 {@link #toImportMode}로 모드를 정하고 {@link #read}로 행을 읽는다. 행의 검증과 저장은 Service가 한다.
 */
public final class CsvUtil {

    /** 가져올 수 있는 행 수의 상한 */
    public static final int MAX_IMPORT_ROWS = 1_000;

    /** 가져올 수 있는 파일 크기의 상한(10MB) */
    public static final long MAX_IMPORT_BYTES = 10L * 1024 * 1024;

    private static final String FORMAT = "csv";

    private static final String BOM = "\uFEFF";

    private CsvUtil() {
    }

    // ---------- 추출 ----------

    /**
     * 추출 파일을 생성한다.
     *
     * @param format   요청의 format. 없으면 csv이다. csv가 아니면 400이다
     * @param baseName 확장자를 뺀 파일 이름
     * @param header   열 이름
     * @param rows     header와 같은 순서의 값 목록. 상한({@link ExportFile#MAX_ROWS})을 넘으면 400이다
     */
    public static ExportFile toExportFile(String format, String baseName, List<String> header,
            List<? extends List<?>> rows) {
        if (format != null && !format.equalsIgnoreCase(FORMAT)) {
            throw ApiException.validation("format", format, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
        }
        if (rows.size() > ExportFile.MAX_ROWS) {
            throw ApiException.validation("format", format, CommonErrorCode.COMMON_LIMIT_EXCEEDED);
        }
        StringBuilder text = new StringBuilder(BOM);
        appendLine(text, header);
        for (List<?> row : rows) {
            appendLine(text, row);
        }
        return new ExportFile(baseName + "." + FORMAT, text.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void appendLine(StringBuilder text, List<?> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                text.append(',');
            }
            text.append(escape(values.get(i)));
        }
        text.append("\r\n");
    }

    /** 쉼표, 따옴표, 줄바꿈이 있으면 따옴표로 감싼다. 수식으로 해석되는 값은 앞에 작은따옴표를 붙인다. */
    private static String escape(Object value) {
        String s = value == null ? "" : value.toString();
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0 && !(value instanceof Number)) {
            s = "'" + s;
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    // ---------- 가져오기 ----------

    /** 요청의 mode를 변환한다. 없으면 VALIDATE이고 validate, commit이 아니면 400이다. */
    public static ImportMode toImportMode(String mode) {
        if (mode == null || mode.equalsIgnoreCase(ImportMode.VALIDATE.getValue())) {
            return ImportMode.VALIDATE;
        }
        if (mode.equalsIgnoreCase(ImportMode.COMMIT.getValue())) {
            return ImportMode.COMMIT;
        }
        throw ApiException.validation("mode", mode, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
    }

    /**
     * csv 파일을 읽어 행 목록(열 이름 → 값)으로 반환한다. 첫 줄은 열 이름이고 빈 줄은 건너뛴다. 값의 앞뒤 공백은 제거하며 빈 값은 null이다.
     * 파일이 없거나, csv가 아니거나, 크기나 행 수가 상한을 넘으면 400이다.
     */
    public static List<Map<String, String>> read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.validation("file", null, CommonErrorCode.COMMON_REQUIRED);
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (!name.endsWith("." + FORMAT)) {
            throw ApiException.validation("file", file.getOriginalFilename(), CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
        }
        if (file.getSize() > MAX_IMPORT_BYTES) {
            throw ApiException.validation("file", file.getOriginalFilename(), CommonErrorCode.COMMON_LIMIT_EXCEEDED);
        }
        List<List<String>> lines = parse(readText(file));
        if (lines.isEmpty()) {
            throw ApiException.validation("file", file.getOriginalFilename(), CommonErrorCode.COMMON_REQUIRED);
        }
        if (lines.size() - 1 > MAX_IMPORT_ROWS) {
            throw ApiException.validation("file", file.getOriginalFilename(), CommonErrorCode.COMMON_LIMIT_EXCEEDED);
        }
        List<String> header = lines.get(0).stream().map(String::trim).toList();
        List<Map<String, String>> rows = new ArrayList<>();
        for (List<String> line : lines.subList(1, lines.size())) {
            Map<String, String> row = new LinkedHashMap<>();
            for (int i = 0; i < header.size(); i++) {
                String value = i < line.size() ? line.get(i).trim() : "";
                row.put(header.get(i), value.isEmpty() ? null : value);
            }
            rows.add(row);
        }
        return rows;
    }

    private static String readText(MultipartFile file) {
        try {
            String text = new String(file.getBytes(), StandardCharsets.UTF_8);
            return text.startsWith(BOM) ? text.substring(1) : text;
        } catch (IOException e) {
            throw ApiException.validation("file", file.getOriginalFilename(), CommonErrorCode.COMMON_BODY_UNREADABLE);
        }
    }

    /** 따옴표로 감싼 값 안의 쉼표, 줄바꿈, 따옴표("")를 해석해 줄과 값으로 나눈다. */
    private static List<List<String>> parse(String text) {
        List<List<String>> lines = new ArrayList<>();
        List<String> line = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    cell.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                line.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                line.add(cell.toString());
                cell.setLength(0);
                addIfNotBlank(lines, line);
                line = new ArrayList<>();
            } else {
                cell.append(c);
            }
        }
        line.add(cell.toString());
        addIfNotBlank(lines, line);
        return lines;
    }

    private static void addIfNotBlank(List<List<String>> lines, List<String> line) {
        if (line.stream().anyMatch(value -> !value.isBlank())) {
            lines.add(line);
        }
    }
}
