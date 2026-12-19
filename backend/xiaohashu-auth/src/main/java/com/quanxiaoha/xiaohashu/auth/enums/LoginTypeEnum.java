package com.quanxiaoha.xiaohashu.auth.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Objects;

@Getter
@AllArgsConstructor

public enum LoginTypeEnum {

    VERIFICATION_CODE(1),
    PASSWORD(2);


    private final Integer value;

    public static LoginTypeEnum valueOf(Integer code)
    {
        for (LoginTypeEnum typeEnum : LoginTypeEnum.values()) {
            if(Objects.equals(code,typeEnum.getValue()))
            {
                return typeEnum;
            }
        }
        return null;
    }

}
