package com.quanxiaoha.framework.common.exception;


import lombok.Data;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BizException extends RuntimeException implements BaseExceptionInterface{
    public BizException(BaseExceptionInterface be) {
        this.errorCode = be.getErrorCode();
        this.errorMessage = be.getErrorMessage();
    }

    private String errorCode;
    private String errorMessage;



}
