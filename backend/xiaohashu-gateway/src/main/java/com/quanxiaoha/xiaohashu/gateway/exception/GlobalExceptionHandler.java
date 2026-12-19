package com.quanxiaoha.xiaohashu.gateway.exception;



import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.SaTokenException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.gateway.enums.ResponseCodeEnum;
import jakarta.annotation.Nonnull;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;

import org.springframework.core.io.buffer.DataBufferFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
@Slf4j
public class GlobalExceptionHandler implements ErrorWebExceptionHandler {

    @Resource
    private ObjectMapper objectMapper;

    @Override
    public Mono<Void> handle(ServerWebExchange exchange,@Nonnull Throwable ex) {

        ServerHttpResponse response = exchange.getResponse();

        Response<?> r;
        log.error("==> 全局异常捕获：",ex);
        if(ex instanceof NotLoginException)
        {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            r = Response.fail(ResponseCodeEnum.UNAUTHORIZED.getErrorCode(),ex.getMessage());
        } else if (ex instanceof NotPermissionException) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            r = Response.fail(ResponseCodeEnum.UNAUTHORIZED);
        } else {
            r = Response.fail(ResponseCodeEnum.SYSTEM_ERROR);
        }
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        return response.writeWith(Mono.fromSupplier(()->{
            DataBufferFactory bufferFactory = response.bufferFactory();
            try{
                return bufferFactory.wrap(objectMapper.writeValueAsBytes(r));
            } catch (Exception e) {
                return bufferFactory.wrap(new byte[0]);
            }
        }));

    }
}
