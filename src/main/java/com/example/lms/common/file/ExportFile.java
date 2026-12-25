package com.example.lms.common.file;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 추출한 파일. Service가 생성해 반환하고 Controller가 {@link FileResponseUtil#attachment}로 응답한다. */
@Getter
@RequiredArgsConstructor
public class ExportFile {

    /** 한 번에 추출할 수 있는 행 수의 상한 */
    public static final int MAX_ROWS = 50_000;

    /** 확장자를 포함한 파일 이름 */
    private final String fileName;

    private final byte[] content;
}
