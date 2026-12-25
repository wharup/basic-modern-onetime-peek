package com.example.lms.common.file;

import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** 파일을 내려받는 응답의 생성. */
public final class FileResponseUtil {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private FileResponseUtil() {
    }

    /** 추출한 파일을 첨부 파일로 응답한다. */
    public static ResponseEntity<byte[]> attachment(ExportFile file) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(file.getFileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(CSV)
                .body(file.getContent());
    }
}
