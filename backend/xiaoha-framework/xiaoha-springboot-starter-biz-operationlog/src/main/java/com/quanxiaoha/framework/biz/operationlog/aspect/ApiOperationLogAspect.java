package com.quanxiaoha.framework.biz.operationlog.aspect;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;

@Aspect
@Slf4j
public class ApiOperationLogAspect {

    @Pointcut("@annotation(com.quanxiaoha.framework.biz.operationlog.aspect.ApiOperationLog)")
    public void apiOperationLog(){}

    @Around("apiOperationLog()")
    public Object operationLog(ProceedingJoinPoint joinPoint) throws Throwable {

        long start = System.nanoTime();
        String description = getAnnotationDescription(joinPoint);
        // 登录请求和返回值可能包含口令或令牌，只记录操作和耗时。
        try {
            return joinPoint.proceed();
        } finally {
            log.info("接口 {} [{}] 耗时 {} ms", description, joinPoint.getSignature().toShortString(),
                    (System.nanoTime() - start) / 1_000_000);
        }
    }

    private String getAnnotationDescription(ProceedingJoinPoint joinPoint) {

        MethodSignature methodSignature = (MethodSignature) joinPoint.getSignature();
        ApiOperationLog a =  methodSignature.getMethod().getAnnotation(ApiOperationLog.class);
        return a.description();
    }

}
