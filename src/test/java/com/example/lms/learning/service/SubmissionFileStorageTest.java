package com.example.lms.learning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

/** 제출물의 첨부 파일의 규칙(확장자, 크기, 이름, 경로)과 저장을 스프링 없이 확인한다. */
class SubmissionFileStorageTest {

    @TempDir
    Path uploadDir;

    @Test
    void 허용하는_확장자는_대소문자를_구분하지_않는다() {
        //1. 허용하는 확장자를 모두 확인
        for (String extension : new String[] { "pdf", "docx", "hwp", "hwpx", "zip", "png", "jpg", "jpeg", "txt" }) {
            assertThat(SubmissionFileStorage.isAllowed(file("보고서." + extension))).as(extension).isTrue();
        }
        assertThat(SubmissionFileStorage.isAllowed(file("보고서.PDF"))).isTrue();

        //2. 허용하지 않는 확장자, 확장자나 이름이 없는 파일 확인
        // 마지막 확장자로 판단한다
        for (String name : new String[] { "실행.exe", "보고서.pdf.exe", "보고서", "pdf", "보고서.", "" }) {
            assertThat(SubmissionFileStorage.isAllowed(file(name))).as(name).isFalse();
        }
    }

    @Test
    void 파일은_20MB까지_허용한다() {
        //1. 20MB와 그보다 1바이트 큰 파일 확인
        MultipartFile file = mock(MultipartFile.class);
        when(file.getSize()).thenReturn(20L * 1024 * 1024);
        assertThat(SubmissionFileStorage.isTooLarge(file)).isFalse();
        when(file.getSize()).thenReturn(20L * 1024 * 1024 + 1);
        assertThat(SubmissionFileStorage.isTooLarge(file)).isTrue();
    }

    @Test
    void 원본_이름에서_폴더_경로를_제거하고_긴_이름은_확장자가_남도록_앞부분을_제거한다() {
        //1. 폴더 경로가 제거되는지 확인
        assertThat(SubmissionFileStorage.getFileName(file("../../etc/보고서.pdf"))).isEqualTo("보고서.pdf");
        assertThat(SubmissionFileStorage.getFileName(file("C:\\문서\\보고서.pdf"))).isEqualTo("보고서.pdf");

        //2. 255자를 초과하는 이름은 끝의 255자만 남는지 확인
        assertThat(SubmissionFileStorage.getFileName(file("가".repeat(300) + ".pdf"))).hasSize(255)
                .endsWith("가.pdf");
    }

    @Test
    void 저장할_경로는_원본_이름과_무관하고_파일마다_다르다() {
        //1. 같은 파일로 두 번 생성한 경로 확인
        MultipartFile file = file("../보고서.PDF");
        String first = SubmissionFileStorage.createPath(file);
        assertThat(first).matches("submissions/[0-9a-f-]{36}\\.pdf");
        assertThat(SubmissionFileStorage.createPath(file)).isNotEqualTo(first);
    }

    @Test
    void 업로드_폴더_아래의_경로에_파일을_저장한다() {
        //1. 폴더가 없는 상태에서 저장
        MultipartFile file = file("보고서.pdf");
        String path = SubmissionFileStorage.createPath(file);
        new SubmissionFileStorage(uploadDir.toString()).store(file, path);

        //2. 그 경로에 내용이 저장되었는지 확인
        assertThat(uploadDir.resolve(path)).hasBinaryContent(new byte[] { 1, 2, 3 });
    }

    private static MultipartFile file(String name) {
        return new MockMultipartFile("file", name, "application/octet-stream", new byte[] { 1, 2, 3 });
    }
}
