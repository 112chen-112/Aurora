package com.quanxiaoha.xiaohashu.oss.enums;

import com.quanxiaoha.framework.common.exception.BaseExceptionInterface;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;


@AllArgsConstructor
@NoArgsConstructor
@Getter
public enum ResponseCodeEnum implements BaseExceptionInterface {


    //----通用异常状态码----
    SYSTEM_ERROR("OSS-10000","出错了，勇者正在打败魔王"),
    PARAM_NOT_VALID("OSS-10001","参数错误"),
    ;
    private String errorCode;
    private String errorMessage;
}
