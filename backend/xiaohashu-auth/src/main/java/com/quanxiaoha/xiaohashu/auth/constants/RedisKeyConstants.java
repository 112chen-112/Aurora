package com.quanxiaoha.xiaohashu.auth.constants;

public class RedisKeyConstants {

    private static final String VERIFICATION_CODE_KEY_PREFIX = "verification_code:";
    public static  String buildVerificationCodeKey(String phone)
    {
        return VERIFICATION_CODE_KEY_PREFIX+phone;
    }

    public static final String XIAOHASHU_ID_GENERATOR_KEY = "xiaohashu.id.generator";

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
}
