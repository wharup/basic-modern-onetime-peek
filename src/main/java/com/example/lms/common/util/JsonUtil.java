package com.example.lms.common.util;

import java.util.List;
import java.util.Map;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 코드 안에서 값을 JSON 문자열로 저장하거나 다시 읽을 때 쓴다(이력의 스냅샷 등). API의 요청과 응답을 변환하는 매퍼와는 별도로 두어,
 * API의 JSON 설정을 변경해도 저장된 형식이 달라지지 않게 한다.
 */
public final class JsonUtil {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private JsonUtil() {
    }

    public static String toJson(Object value) {
        return MAPPER.writeValueAsString(value);
    }

    /** JSON 객체를 맵으로 읽는다. 속성의 순서는 JSON에 적힌 순서이다. */
    public static Map<String, Object> toMap(String json) {
        return MAPPER.readValue(json, MAP);
    }

    /** JSON 배열을 목록으로 읽는다. null이면 빈 목록이다. */
    public static <T> List<T> toList(String json, Class<T> elementType) {
        if (json == null) {
            return List.of();
        }
        return MAPPER.readValue(json, MAPPER.getTypeFactory().constructCollectionType(List.class, elementType));
    }
}
