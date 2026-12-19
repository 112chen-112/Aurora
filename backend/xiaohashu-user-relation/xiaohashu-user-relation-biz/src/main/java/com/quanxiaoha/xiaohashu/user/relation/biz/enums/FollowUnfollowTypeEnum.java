package com.quanxiaoha.xiaohashu.user.relation.biz.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter

public enum FollowUnfollowTypeEnum {

    Follow(1),
    Unfollow(0),
    ;
    private final Integer code;

}
