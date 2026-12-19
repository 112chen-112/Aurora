package com.quanxiaoha.xiaohashu.count.biz.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum LikeUnlikeTypeEnum {

    LIKE(1),
    UNLIKE(0),

    ;
    private final Integer code;
}
