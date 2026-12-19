package com.quanxiaoha.xiaohashu.gateway.constants;

public class RedisConstants {

    /**
     * 用户对应角色集合 KEY 前缀
     */
    public static final String USER_ROLES_KEY_PREFIX = "user:roles:";

    /**
     * 角色对应的权限集合 KEY 前缀
     */
    public static final String ROLE_PERMISSIONS_KEY_PREFIX = "role:permissions:";

    /**
     * 构建角色对应的权限集合 KEY
     * @param roleKey
     * @return
     */
    public static String buildRolePermissionsKey(String roleKey)
    {
        return ROLE_PERMISSIONS_KEY_PREFIX + roleKey;
    }

    /**
     * 构建用户-角色 KEY
     * @param userId
     * @return
     */

    public static String buildUserRolesKey(Long userId)
    {
        return USER_ROLES_KEY_PREFIX + userId;
    }
}
