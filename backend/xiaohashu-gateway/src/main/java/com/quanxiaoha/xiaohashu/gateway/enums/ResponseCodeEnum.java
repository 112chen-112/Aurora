package com.quanxiaoha.xiaohashu.gateway.enums;

import com.quanxiaoha.framework.common.exception.BaseExceptionInterface;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;


@Getter
@Slf4j
@NoArgsConstructor
@AllArgsConstructor
public enum ResponseCodeEnum implements BaseExceptionInterface {

    SYSTEM_ERROR("500","系统繁忙，勇者大人正在debug..."),
    UNAUTHORIZED("401","权限不足"),
    ;
    private String errorMessage;

    private String errorCode;

}
