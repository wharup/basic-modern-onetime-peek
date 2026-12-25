package com.example.lms.common.file;

import com.fasterxml.jackson.annotation.JsonValue;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 가져오기의 실행 모드. 요청의 mode가 없으면 VALIDATE이다. 응답에도 요청과 같은 소문자 값을 쓴다. */
@Getter
@RequiredArgsConstructor
public enum ImportMode {

    /** 검증만 한다. 오류 행이 있어도 200으로 결과를 반환한다. */
    VALIDATE("validate"),

    /** 저장한다. 오류 행이 하나라도 있으면 저장하지 않고 400을 반환한다. */
    COMMIT("commit");

    @JsonValue
    private final String value;
}
