package com.quanxiaoha.framework.common.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum StatusEnum {

    //TODO数据库有四种状态
    ENABLE(1),
    DISABLED(2);


    private final Integer value;
}
