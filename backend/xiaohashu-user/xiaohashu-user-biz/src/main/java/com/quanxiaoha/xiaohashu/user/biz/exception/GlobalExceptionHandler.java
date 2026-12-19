package com.quanxiaoha.xiaohashu.user.biz.exception;


import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.framework.common.response.Response;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;

@Slf4j
@ControllerAdvice
public class GlobalExceptionHandler {

    @ResponseBody
    @ExceptionHandler({BizException.class})
    public Response<?> handleBizException(HttpServletRequest hr, BizException e)
    {
        log.warn("{} request fail, errorCode:{},errorMessage:{}",hr.getRequestURL(),e.getErrorCode(),e.getErrorMessage());
        return Response.fail(e);
    }
}
