package com.quanxiaoha.framework.biz.operationlog.aspect;


import com.quanxiaoha.framework.common.util.JsonUtil;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;

import java.util.Arrays;
import java.util.stream.Collectors;

@Aspect
@Slf4j
public class ApiOperationLogAspect {

    @Pointcut("@annotation(com.quanxiaoha.framework.biz.operationlog.aspect.ApiOperationLog)")
    public void apiOperationLog(){}


    @Around("apiOperationLog()")
    public Object operationLog(ProceedingJoinPoint joinPoint) throws Throwable {

        //获得请求时间
        Long startTime = System.currentTimeMillis();

        //获得请求的方法名和类名
        String methodName = joinPoint.getSignature().getName();
        String className = joinPoint.getTarget().getClass().getName();
        //获得注解信息
        String description = this.getAnnotationDescription(joinPoint);
        //获得方法参数 打印入参信息
        Object[] args = joinPoint.getArgs();
        String argsJsonStr = Arrays.stream(args).map(JsonUtil.toJsonStr()).collect(Collectors.joining(","));

        // 打印请求相关参数
        log.info("====== 请求开始: [{}], 入参: {}, 请求类: {}, 请求方法: {} =================================== ",
                description, argsJsonStr, className, methodName);

         //执行方法
        Object r = joinPoint.proceed();

        //获得方法执行结束时间并计算时间
        Long duringTime = System.currentTimeMillis() - startTime;

        log.info("====== 请求结束: 耗时：{} ms,出参：[{}] =================================== ",
                duringTime, JsonUtil.toJsonString(r));
        //打印返回信息并返回
        return r;
    }

    private String getAnnotationDescription(ProceedingJoinPoint joinPoint) {

        MethodSignature methodSignature = (MethodSignature) joinPoint.getSignature();
        ApiOperationLog a =  methodSignature.getMethod().getAnnotation(ApiOperationLog.class);
        return a.description();
    }

}
