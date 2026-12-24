package com.example.lms.security;

import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.method.MethodAuthorizationDeniedHandler;
import org.springframework.stereotype.Component;

import com.example.lms.common.error.ApiException;

/**
 * {@link RequirePermission}이 거부되었을 때 호출된다. 인증되지 않았으면 401, 권한이 없으면 403이며
 * 403에는 필요한 권한을 추가 정보로 담는다.
 */
@Component
public class PermissionDeniedHandler implements MethodAuthorizationDeniedHandler {

    @Override
    public Object handleDeniedInvocation(MethodInvocation invocation, AuthorizationResult result) {
        Class<?> targetClass = invocation.getThis() == null ? null : AopUtils.getTargetClass(invocation.getThis());
        RequirePermission required = AnnotatedElementUtils.findMergedAnnotation(
                AopUtils.getMostSpecificMethod(invocation.getMethod(), targetClass), RequirePermission.class);
        if (required == null) {
            throw ApiException.forbidden();
        }
        PermissionChecker.requirePermission(required.value());
        throw ApiException.forbidden(required.value());
    }
}
