package com.example.lms.learning.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.example.lms.common.util.UuidV7;

/**
 * 제출물의 첨부 파일 저장. 저장 경로는 서버가 생성하고 원본 파일 이름은 경로에 쓰지 않는다. 저장할 폴더를 설정({@code app.upload-dir})에서
 * 읽으므로 빈이다.
 *
 * <p>허용하는 파일인지는 판단만 하고 boolean을 반환한다. 허용하지 않을 때의 응답은 묻는 Service의 본문이 정한다.
 */
@Component
public class SubmissionFileStorage {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "docx", "hwp", "hwpx", "zip", "png", "jpg",
            "jpeg", "txt");

    /** 파일 크기의 상한(20MB) */
    private static final long MAX_BYTES = 20L * 1024 * 1024;

    /** SUBMISSION.FILE_NAME의 길이 */
    private static final int MAX_FILE_NAME_LENGTH = 255;

    private static final String FOLDER = "submissions";

    private final Path uploadDir;

    public SubmissionFileStorage(@Value("${app.upload-dir}") String uploadDir) {
        this.uploadDir = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    /** 허용하는 확장자인가. 대소문자는 구분하지 않으며 확장자가 없는 파일은 허용하지 않는다. */
    public static boolean isAllowed(MultipartFile file) {
        return ALLOWED_EXTENSIONS.contains(getExtension(file));
    }

    public static boolean isTooLarge(MultipartFile file) {
        return file.getSize() > MAX_BYTES;
    }

    /** 원본 파일 이름에서 폴더 경로를 제거한다. 저장할 수 있는 길이를 초과하면 확장자가 남도록 앞부분을 제거한다. */
    public static String getFileName(MultipartFile file) {
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String name = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1);
        return name.length() > MAX_FILE_NAME_LENGTH ? name.substring(name.length() - MAX_FILE_NAME_LENGTH) : name;
    }

    /** 저장할 경로(업로드 폴더 기준)를 생성한다. 파일은 저장하지 않는다. */
    public static String createPath(MultipartFile file) {
        return FOLDER + "/" + UuidV7.next() + "." + getExtension(file);
    }

    private static String getExtension(MultipartFile file) {
        String name = getFileName(file);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** @param path {@link #createPath}가 생성한 경로 */
    public void store(MultipartFile file, String path) {
        Path target = uploadDir.resolve(path);
        try {
            Files.createDirectories(target.getParent());
            file.transferTo(target);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
