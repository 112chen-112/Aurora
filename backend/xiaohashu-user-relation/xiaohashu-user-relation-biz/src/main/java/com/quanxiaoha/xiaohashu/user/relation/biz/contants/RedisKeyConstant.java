package com.quanxiaoha.xiaohashu.user.relation.biz.contants;

public class RedisKeyConstant {

    private static final String USER_FOLLOWING_KEY_PREFIX = "following:";
    public static String buildUserFollowingKey(Long userId) {
        return USER_FOLLOWING_KEY_PREFIX + userId;
    }

    private static final String USER_FANS_KEY_PREFIX = "fan:";
    public static String buildUserFansKey(Long userId)
    {
        return USER_FANS_KEY_PREFIX +userId;
    }
}
