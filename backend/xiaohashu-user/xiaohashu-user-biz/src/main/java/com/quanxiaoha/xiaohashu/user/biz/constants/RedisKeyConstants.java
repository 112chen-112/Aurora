package com.quanxiaoha.xiaohashu.user.biz.constants;

public class RedisKeyConstants {


    private static String USER_ROLE_KEY_PREFIX = "user:roles:";

    public static String buildUserRoleKey(Long userId)
    {
        return USER_ROLE_KEY_PREFIX+userId;
    }

    private static final String ROLE_PERMISSIONS_KEY_PREFIX = "role:permissions:";

    public static String buildRolePermissionsKey(String roleKey)
    {
        return ROLE_PERMISSIONS_KEY_PREFIX+roleKey;
    }

    private static String USER_INFO_KEY_PREFIX = "user:info:";

    public static String buildUserInfoKey(Long userId)
    {
        return USER_INFO_KEY_PREFIX+userId;
    }



}
