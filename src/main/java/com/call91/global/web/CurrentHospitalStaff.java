package com.call91.global.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 현재 요청의 병원 담당자 ID를 주입받기 위한 어노테이션
 * X-Hospital-Staff-Id 헤더 값을 컨트롤러 파라미터로 받음
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CurrentHospitalStaff {
}
