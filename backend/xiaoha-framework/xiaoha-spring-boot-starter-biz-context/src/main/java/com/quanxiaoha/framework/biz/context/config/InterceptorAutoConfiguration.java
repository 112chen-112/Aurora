package com.quanxiaoha.framework.biz.context.config;

import com.quanxiaoha.framework.biz.context.interceptor.FeignRequestInterceptor;
import feign.RequestInterceptor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
public class InterceptorAutoConfiguration {

    @Bean
    public RequestInterceptor feignRequestInterceptor()
    {
        return new FeignRequestInterceptor();
    }
}
