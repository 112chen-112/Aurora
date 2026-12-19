package com.quanxiaoha.xiaohashu.user.relation.biz.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Objects;

@AllArgsConstructor
@Getter
public enum LuaResultEnum {

    // ZSET 不存在
    ZSET_NOT_EXIST(-1L),
    // 关注已达到上限
    FOLLOW_LIMIT(-2L),
    // 已经关注了该用户
    ALREADY_FOLLOWED(-3L),
    // 关注成功
    FOLLOW_SUCCESS(0L),

    // 未关注该用户
    NOT_FOLLOWED(-4L),
    ;
    public static LuaResultEnum valueOf(Long code)
    {
        for (LuaResultEnum e : LuaResultEnum.values()) {
            if (Objects.equals(e.getCode(),code))
            {
                return e;
            }
        }
        return null;
    }

    private final Long code;
}
