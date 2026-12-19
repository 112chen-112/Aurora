package com.quanxiaoha.xiaohashu.gateway.auth;
import com.alibaba.cloud.commons.lang.StringUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quanxiaoha.xiaohashu.gateway.constants.RedisConstants;
import jakarta.annotation.Resource;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import cn.dev33.satoken.stp.StpInterface;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import cn.hutool.core.collection.CollUtil;
@Slf4j
@Component
public class StpInterfaceImpl implements StpInterface {

    @Resource
    private RedisTemplate<String,String> redisTemplate;
    @Resource
    private ObjectMapper objectMapper;

    @SneakyThrows
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {

        log.info("## 获取用户权限列表，LoginId：{}",loginId);
        List<String> permissionList = new ArrayList<>();

        String userKey = RedisConstants.buildUserRolesKey(Long.valueOf(loginId.toString()));
        String roles = redisTemplate.opsForValue().get(userKey);
        if(StringUtils.isBlank(roles))
        {
            return null;
        }
        List<String> roleKeyList = objectMapper.readValue(roles, new TypeReference<List<String>>() {});
        List<String> rolePermissionKeyList = roleKeyList.stream().map(RedisConstants::buildRolePermissionsKey).toList();

        List<String> rolePermissionList = redisTemplate.opsForValue().multiGet(rolePermissionKeyList);
        if(CollUtil.isEmpty(rolePermissionList))
        {
            return null;
        }

        rolePermissionList.forEach(sl->{
                System.out.println("rolePermissionList: "+sl);
            try {
                if(StringUtils.isBlank(sl))
                {
                    log.warn("出现了blank value");
                    return;
                }
                List<String> l = objectMapper.readValue(sl, new TypeReference<List<String>>() {});

                permissionList.addAll(l);
            } catch (JsonProcessingException e) {
                log.error("==>Json 解析错误：",e);
            }
        });
        return permissionList;
    }

    @SneakyThrows
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {

        log.info("## 获取用户角色列表，LoginId：{}",loginId);

        String userKey = RedisConstants.buildUserRolesKey(Long.valueOf(loginId.toString()));
        String roles = redisTemplate.opsForValue().get(userKey);

        if(StringUtils.isBlank(roles))
        {
            return null;
        }
        return objectMapper.readValue(roles, new TypeReference<List<String>>() {});
    }
}
