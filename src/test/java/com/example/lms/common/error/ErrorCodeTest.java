package com.example.lms.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.filter.AssignableTypeFilter;

/** 모든 업무 영역의 오류 코드에 메시지가 있는지 확인한다. 영역을 추가해도 이 테스트가 함께 검사한다. */
class ErrorCodeTest {

    @Test
    void 모든_코드에_한국어와_영어_메시지가_있다() throws Exception {
        //1. 메시지 파일과 모든 오류 코드 읽기
        ResourceBundleMessageSource messages = messageSource();
        List<ErrorCode> codes = allCodes();
        assertThat(codes).isNotEmpty();
        for (ErrorCode code : codes) {
            //2. 한국어와 영어 메시지가 있는지 확인
            for (Locale locale : List.of(Locale.KOREAN, Locale.ENGLISH)) {
                String message = messages.getMessage(code.getMessageKey(), null, null, locale);
                assertThat(message).as(code.getMessageKey() + " (" + locale + ")").isNotBlank();
            }

            //3. 두 언어의 메시지에 들어가는 값이 같은지 확인
            assertThat(placeholders(messages.getMessage(code.getMessageKey(), null, Locale.ENGLISH)))
                    .as(code.getMessageKey() + " 한국어와 영어 메시지의 {이름}이 다름")
                    .isEqualTo(placeholders(messages.getMessage(code.getMessageKey(), null, Locale.KOREAN)));

            //4. 영어 메시지가 한국어를 그대로 쓰지 않았는지 확인
            assertThat(messages.getMessage(code.getMessageKey(), null, Locale.ENGLISH))
                    .as(code.getMessageKey() + " 영어 메시지가 한국어와 같음")
                    .isNotEqualTo(messages.getMessage(code.getMessageKey(), null, Locale.KOREAN));
        }
    }

    private static java.util.Set<String> placeholders(String message) {
        java.util.Set<String> names = new java.util.TreeSet<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\{(\\w+)}").matcher(message);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    /** com.example.lms 아래에서 ErrorCode를 구현한 enum의 모든 상수. */
    private static List<ErrorCode> allCodes() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(ErrorCode.class));
        List<ErrorCode> codes = new ArrayList<>();
        for (var definition : scanner.findCandidateComponents("com.example.lms")) {
            Class<?> type = Class.forName(definition.getBeanClassName());
            if (type.isEnum()) {
                codes.addAll(List.of((ErrorCode[]) type.getEnumConstants()));
            }
        }
        return codes;
    }

    /** resources/messages 아래의 모든 메시지 파일을 읽는다. application.yml의 설정과 같은 방식이다. */
    private static ResourceBundleMessageSource messageSource() {
        try {
            ResourceBundleMessageSource source = new ResourceBundleMessageSource();
            List<String> basenames = new ArrayList<>();
            for (Resource resource : new PathMatchingResourcePatternResolver()
                    .getResources("classpath:messages/*.properties")) {
                String name = resource.getFilename().replace(".properties", "");
                if (!name.contains("_")) {
                    basenames.add("messages/" + name);
                }
            }
            source.setBasenames(basenames.toArray(String[]::new));
            source.setDefaultEncoding("UTF-8");
            source.setFallbackToSystemLocale(false);
            return source;
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
