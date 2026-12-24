package com.example.lms.common.paging;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;

import com.example.lms.common.validation.SortOptions;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.StringSchema;

/** 요청 객체에 {@link SortOptions}가 붙은 필드가 있으면, 그 이름의 쿼리 파라미터에 허용 값을 표시한다. */
@Component
public class SortOptionsOperationCustomizer implements OperationCustomizer {

    @Override
    public Operation customize(Operation operation, HandlerMethod handlerMethod) {
        if (operation.getParameters() == null) {
            return operation;
        }
        for (MethodParameter parameter : handlerMethod.getMethodParameters()) {
            for (Class<?> type = parameter.getParameterType(); type != null && !type.getName().startsWith("java.");
                    type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    SortOptions annotation = field.getAnnotation(SortOptions.class);
                    if (annotation != null) {
                        describe(operation, field.getName(), annotation.value().getEnumConstants());
                    }
                }
            }
        }
        return operation;
    }

    private static void describe(Operation operation, String name, SortOption[] options) {
        List<String> values = Arrays.stream(options).flatMap(o -> o.getOrders().stream()).distinct().toList();
        String allowed = Arrays.stream(options).map(SortOption::toQueryString).collect(Collectors.joining(" | "));
        String defaults = Arrays.stream(options).filter(SortOption::isDefaultSort)
                .map(SortOption::toQueryString).collect(Collectors.joining());
        operation.getParameters().stream()
                .filter(p -> name.equals(p.getName()))
                .forEach(p -> {
                    StringSchema item = new StringSchema();
                    item.setEnum(values);
                    p.setSchema(new ArraySchema().items(item));
                    p.setDescription("정렬 기준. 허용되는 조합 중 하나와 순서까지 일치해야 한다. 허용 조합: " + allowed
                            + ". 기본값: " + defaults);
                });
    }
}
