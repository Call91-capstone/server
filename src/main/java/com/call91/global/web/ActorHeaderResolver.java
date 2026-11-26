package com.call91.global.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * X-Paramedic-Id, X-Hospital-Staff-Id 헤더 값을 컨트롤러 파라미터로 주입하는 Resolver
 */
@Component
public class ActorHeaderResolver implements HandlerMethodArgumentResolver {

    private static final String PARAMEDIC_HEADER = "X-Paramedic-Id";
    private static final String HOSPITAL_STAFF_HEADER = "X-Hospital-Staff-Id";

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentParamedic.class)
                || parameter.hasParameterAnnotation(CurrentHospitalStaff.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter,
                                   ModelAndViewContainer mavContainer,
                                   NativeWebRequest webRequest,
                                   WebDataBinderFactory binderFactory) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);

        if (parameter.hasParameterAnnotation(CurrentParamedic.class)) {
            String paramedicId = request.getHeader(PARAMEDIC_HEADER);
            if (paramedicId == null || paramedicId.isEmpty()) {
                throw new IllegalArgumentException("X-Paramedic-Id 헤더가 필요합니다.");
            }
            return Long.parseLong(paramedicId);
        }

        if (parameter.hasParameterAnnotation(CurrentHospitalStaff.class)) {
            String staffId = request.getHeader(HOSPITAL_STAFF_HEADER);
            if (staffId == null || staffId.isEmpty()) {
                throw new IllegalArgumentException("X-Hospital-Staff-Id 헤더가 필요합니다.");
            }
            return Long.parseLong(staffId);
        }

        return null;
    }
}
