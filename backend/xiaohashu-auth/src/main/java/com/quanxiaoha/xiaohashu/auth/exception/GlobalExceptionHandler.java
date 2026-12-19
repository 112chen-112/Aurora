package com.quanxiaoha.xiaohashu.auth.exception;


import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.auth.enums.ResponseCodeEnum;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Optional;

@ControllerAdvice
@Slf4j
public class GlobalExceptionHandler {


    @ResponseBody
    @ExceptionHandler({BizException.class})
    public Response<Object> handleBizException(HttpServletRequest hr, BizException e)
    {
        log.warn("{} request fail, errorCode:{},errorMessage:{}",hr.getRequestURL(),e.getErrorCode(),e.getErrorMessage());
        return Response.fail(e);
    }


    @ResponseBody
    @ExceptionHandler({MethodArgumentNotValidException.class})
    public Response<Object> handleArgsNotValidException(HttpServletRequest hr,MethodArgumentNotValidException e)
    {
        String errorCode = ResponseCodeEnum.PARAM_NOT_VALID.getErrorCode();
        BindingResult br = e.getBindingResult();

        StringBuilder sb = new StringBuilder();

        Optional.ofNullable(br.getFieldErrors()).ifPresent(errors->{
            errors.forEach(error->{
                sb.append(error.getField()).append(" ").append(error.getDefaultMessage())
                        .append(",当前值：'")
                        .append(error.getRejectedValue())
                        .append("';");
            });
        });
        String errorMessage = sb.toString();

        return Response.fail(errorCode,errorMessage);

    }


    @ResponseBody
    @ExceptionHandler({IllegalArgumentException.class})
    public Response<Object> handleIllegalArgumentException(HttpServletRequest hr,IllegalArgumentException e)
    {
        String errorCode = ResponseCodeEnum.SYSTEM_ERROR.getErrorCode();

        String errorMessage = e.getMessage();

        log.error("{} error occurred.验证码为空。",hr.getRequestURL(),e);

        return Response.fail(errorCode,errorMessage);
    }


    @ResponseBody
    @ExceptionHandler({Exception.class})
    public Response<Object> handleOtherException(HttpServletRequest hr,Exception e)
    {
        log.error("{} error occurred.",hr.getRequestURL(),e);
        return Response.fail(ResponseCodeEnum.SYSTEM_ERROR);
    }




}
