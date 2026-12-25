package com.example.lms.common.file;

/** 가져오기의 실행 모드. 요청의 mode가 없으면 VALIDATE이다. */
public enum ImportMode {

    /** 검증만 한다. 오류 행이 있어도 200으로 결과를 반환한다. */
    VALIDATE,

    /** 저장한다. 오류 행이 하나라도 있으면 저장하지 않고 400을 반환한다. */
    COMMIT
}
