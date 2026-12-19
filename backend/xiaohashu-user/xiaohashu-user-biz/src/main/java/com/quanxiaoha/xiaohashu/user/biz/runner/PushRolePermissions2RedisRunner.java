package com.quanxiaoha.xiaohashu.user.biz.runner;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.BooleanUtil;
import com.alibaba.nacos.shaded.com.google.common.collect.Lists;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.user.biz.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.user.biz.domain.dataobject.PermissionDO;
import com.quanxiaoha.xiaohashu.user.biz.domain.dataobject.RoleDO;
import com.quanxiaoha.xiaohashu.user.biz.domain.dataobject.RolePermissionDO;
import com.quanxiaoha.xiaohashu.user.biz.domain.mapper.PermissionDOMapper;
import com.quanxiaoha.xiaohashu.user.biz.domain.mapper.RoleDOMapper;
import com.quanxiaoha.xiaohashu.user.biz.domain.mapper.RolePermissionDOMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Component
@Slf4j
public class PushRolePermissions2RedisRunner implements ApplicationRunner {

    private final RoleDOMapper roleDOMapper;
    private final RolePermissionDOMapper rolePermissionDOMapper;
    private final PermissionDOMapper permissionDOMapper;
    private final RedisTemplate<String, Object> redisTemplate;
    private final static String PUSH_PERMISSION_FLAG = "push.permission.flag";

    public PushRolePermissions2RedisRunner(RoleDOMapper roleDOMapper, RolePermissionDOMapper rolePermissionDOMapper, PermissionDOMapper permissionDOMapper, RedisTemplate<String, Object> redisTemplate) {
        this.roleDOMapper = roleDOMapper;
        this.rolePermissionDOMapper = rolePermissionDOMapper;
        this.permissionDOMapper = permissionDOMapper;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        try{

            Boolean pushPermission = redisTemplate.opsForValue().setIfAbsent(PUSH_PERMISSION_FLAG,"FRIEREN",1, TimeUnit.DAYS);
            if(BooleanUtil.isFalse(pushPermission))
            {
                log.info("AUTH: 角色权限信息已经同步，跳过同步。");
                return;
            }


            log.info("==>服务启动，开始同步角色权限信息到Redis");
            List<RoleDO> enableRoles = roleDOMapper.selectEnabledList();
            List<Long> roleIds = enableRoles.stream().map(RoleDO::getId).toList();
            List<RolePermissionDO> rolePermissions = rolePermissionDOMapper.selectByRoleIds(roleIds);

            //（组织角色ID-权限ID）处理成一个map，键是roleId，值是permission数组（Collector的作用是分组，grouping by按条件分组，然后收集成list或者set）。
            Map<Long,List<Long>> roleIdPermissionIdMap = rolePermissions.stream().collect(
                    Collectors.groupingBy(
                            RolePermissionDO::getRoleId,
                            Collectors.mapping(RolePermissionDO::getPermissionId,Collectors.toList()))
            );

            //查询APP端所有被启动的权限

            List<PermissionDO> permissionDOs = permissionDOMapper.selectAppEnableList();

            //（组织权限ID-权限），最终获得一个键为Id，值为permission实体类数组的Map(这里的Collector的使用方式是数组转map)

            Map<Long,PermissionDO> permissionIdPermissionDOMap = permissionDOs.stream().collect(Collectors.toMap(
                    PermissionDO::getId,
                    permissionDO -> permissionDO
            ));

            //组织角色Name-权限s的哈希表，最终整理进redis的是这个
            Map<String,List<String>> roleIdPermissionsMap = new HashMap<>();
            enableRoles.forEach(roleDO -> {
                Long roleId = roleDO.getId();
                String roleKey = roleDO.getRoleKey();

                //通过角色ID，在角色ID-权限ID的map里获得权限ID的数组，遍历这个数组，在权限ID-权限的map里找到权限。
                List<Long> permissionIds = roleIdPermissionIdMap.get(roleId);
                if(CollUtil.isNotEmpty(permissionIds))
                {
                    List<String> permissions = Lists.newArrayList();
                    permissionIds.forEach(permissionId->{

                                PermissionDO permission = permissionIdPermissionDOMap.get(permissionId);
                                if(Objects.nonNull(permission))
                                {
                                    permissions.add(permission.getPermissionKey());
                                }
                            }
                    );
                    roleIdPermissionsMap.put(roleKey,permissions);
                }
            });
            //同步到redis里
            roleIdPermissionsMap.forEach((roleKey,permissions)->{
                String key = RedisKeyConstants.buildRolePermissionsKey(roleKey);
                String value = JsonUtil.toJsonString(permissions);
                redisTemplate.opsForValue().set(key,value);
            });
        }catch(Exception e)
        {
            log.error("==>同步角色权限信息到Redis失败",e);
        }
        log.info("==>角色权限信息同步到Redis完成！");
    }
}
