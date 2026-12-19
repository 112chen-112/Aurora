package com.quanxiaoha.xiaohashu.user.biz.service.Impl;


import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.RandomUtil;
import com.alibaba.nacos.shaded.com.google.common.base.Preconditions;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.google.common.collect.Lists;
import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.quanxiaoha.framework.common.enums.DeleteEnum;
import com.quanxiaoha.framework.common.enums.StatusEnum;
import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.framework.common.util.ParamUtils;

import com.quanxiaoha.xiaohashu.user.biz.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.user.biz.constants.RoleConstants;
import com.quanxiaoha.xiaohashu.user.biz.domain.dataobject.RoleDO;
import com.quanxiaoha.xiaohashu.user.biz.domain.dataobject.UserDO;
import com.quanxiaoha.xiaohashu.user.biz.domain.dataobject.UserRoleDO;
import com.quanxiaoha.xiaohashu.user.biz.domain.mapper.RoleDOMapper;
import com.quanxiaoha.xiaohashu.user.biz.domain.mapper.UserDOMapper;
import com.quanxiaoha.xiaohashu.user.biz.domain.mapper.UserRoleDOMapper;
import com.quanxiaoha.xiaohashu.user.biz.enums.ResponseCodeEnum;
import com.quanxiaoha.xiaohashu.user.biz.enums.SexEnum;
import com.quanxiaoha.xiaohashu.user.biz.model.vo.UpdateUserInfoReqVO;
import com.quanxiaoha.xiaohashu.user.biz.rpc.DistributedIdGeneratorRPCService;
import com.quanxiaoha.xiaohashu.user.biz.rpc.OssRpcService;
import com.quanxiaoha.xiaohashu.user.biz.service.UserService;
import com.quanxiaoha.xiaohashu.user.dto.req.*;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByIdRespDTO;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByPhoneRespDTO;
import io.micrometer.common.util.StringUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@Slf4j
public class UserServiceImpl implements UserService {

    @Resource
    private UserDOMapper userDOMapper;

    @Resource
    private OssRpcService ossRpcService;

    @Resource
    private RedisTemplate<String,Object> redisTemplate;
    @Autowired
    private UserRoleDOMapper userRoleDOMapper;
    @Autowired
    private RoleDOMapper roleDOMapper;

    @Resource(name = "taskExecutor")
    private ThreadPoolTaskExecutor taskExecutor;

    @Resource
    private DistributedIdGeneratorRPCService distributedIdGeneratorRPCService;


    private static final Cache<Long,FindUserByIdRespDTO> LOCAL_CACHE
            = Caffeine.newBuilder()
            .initialCapacity(10000)
            .maximumSize(10000)
            .expireAfterWrite(1,TimeUnit.HOURS)
            .build();


    @Override
    public Response<?> updateUserInfo(UpdateUserInfoReqVO updateUserInfoReqVO) {

        UserDO userDO = new UserDO();
        userDO.setId(LoginUserContextHolder.getUserId());
        boolean needUpdate = false;

        // 头像
        MultipartFile avatarFile = updateUserInfoReqVO.getAvatar();
        if(Objects.nonNull(avatarFile))
        {
            String url = ossRpcService.uploadFile(avatarFile);
            if(StringUtils.isBlank(url))
            {
                throw new BizException(ResponseCodeEnum.UPLOAD_AVATAR_FAIL);
            }
            needUpdate = true;
            userDO.setAvatar(url);
        }
        // 昵称
        String nickName = updateUserInfoReqVO.getNickname();
        if(StringUtils.isNotBlank(nickName))
        {
            Preconditions.checkArgument(ParamUtils.checkNickname(nickName)
                    , ResponseCodeEnum.NICK_NAME_VALID_FAIL.getErrorMessage());
            userDO.setNickname(nickName);
            needUpdate = true;
        }

        String xiaohashuId = updateUserInfoReqVO.getXiaohashuId();
        //小哈书号
        if(StringUtils.isNotBlank(nickName))
        {
            Preconditions.checkArgument(ParamUtils.checkXiaohashuId(xiaohashuId)
                    ,ResponseCodeEnum.XIAOHASHU_ID_VALID_FAIL.getErrorMessage());
            userDO.setXiaohashuId(xiaohashuId);
            needUpdate = true;
        }
        //性别
        Integer sex = updateUserInfoReqVO.getSex();
        if(Objects.nonNull(sex))
        {
            Preconditions.checkArgument(SexEnum.isValid(sex)
                    ,ResponseCodeEnum.SEX_VALID_FAIL.getErrorMessage());
            userDO.setSex(sex);
            needUpdate = true;
        }
        //生日
        LocalDate birthday = updateUserInfoReqVO.getBirthday();
        if(Objects.nonNull(birthday))
        {
            userDO.setBirthday(birthday);
            needUpdate = true;
        }

        //个人简介

        String introduction = updateUserInfoReqVO.getIntroduction();
        if(StringUtils.isNotBlank(introduction))
        {
            Preconditions.checkArgument(ParamUtils.checkLength(introduction,100)
                    ,ResponseCodeEnum.INTRODUCTION_VALID_FAIL.getErrorMessage());
            userDO.setIntroduction(introduction);
            needUpdate = true;
        }
        //背景图
        MultipartFile bgFile = updateUserInfoReqVO.getBackgroundImg();
        if(Objects.nonNull(bgFile))
        {
            String url = ossRpcService.uploadFile(bgFile);
            if(StringUtils.isBlank(url))
            {
                throw new BizException(ResponseCodeEnum.UPLOAD_BACKGROUND_IMG_FAIL);
            }
            userDO.setBackgroundImg(url);
            log.info("==> 调用 oss 服务成功，上传背景图，url：{}", url);
            needUpdate = true;
        }

        if(needUpdate)
        {
            userDO.setUpdateTime(LocalDateTime.now());
            userDOMapper.updateByPrimaryKeySelective(userDO);
        }
        return Response.success();
    }


    @Transactional(rollbackFor = Exception.class)
    @Override
    public Response<Long> register(RegisterUserReqDTO registerUserReqDTO) {

        String phone = registerUserReqDTO.getPhone();
        //看看手机号是否已经注册
        UserDO userDO = userDOMapper.selectByPhone(phone);

        //如果已经注册，就返回用户唯一Id
        if(Objects.nonNull(userDO))
        {
            return Response.success(userDO.getId());
        }
        //如果未注册，就生成一个唯一的xhsId，然后生成用户默认数据并且入库
        String newXhsId = distributedIdGeneratorRPCService.generateXiaohashuId();
        String newUserId = distributedIdGeneratorRPCService.generateUserId();
        Long userId = Long.valueOf(newUserId);
        UserDO u = UserDO.builder().xiaohashuId(newXhsId)
                .id(userId)
                .nickname("小红薯"+newXhsId)
                .status(StatusEnum.ENABLE.getValue())
                .createTime(LocalDateTime.now())
                .updateTime(LocalDateTime.now())
                .isDeleted(DeleteEnum.NO.getValue())
                .phone(phone)
                .build();
        userDOMapper.insert(u);


        //获得用户Id，并且为用户分配一个默认的角色，入库。
//        Long userId = u.getId();
        UserRoleDO userRoleDO = UserRoleDO.builder()
                .userId(userId)
                .createTime(LocalDateTime.now())
                .updateTime(LocalDateTime.now())
                .isDeleted(DeleteEnum.NO.getValue())
                .roleId(RoleConstants.COMMON_USER_ROLE_ID)
                .build();
        userRoleDOMapper.insert(userRoleDO);

        //用户的角色Id存入redis
        RoleDO roleDO = roleDOMapper.selectByPrimaryKey(RoleConstants.COMMON_USER_ROLE_ID);
        List<String> roles = new ArrayList<>(1);
        roles.add(roleDO.getRoleKey());
        String userRoleKey = RedisKeyConstants.buildUserRoleKey(userId);
        redisTemplate.opsForValue().set(userRoleKey, JsonUtil.toJsonString(roles));

        return Response.success(userId);
    }

    @Override
    public Response<FindUserByPhoneRespDTO> findUserByPhone(FindUserByPhoneReqDTO findUserByPhoneReqDTO) {

        String phone = findUserByPhoneReqDTO.getPhone();

        UserDO userDO = userDOMapper.selectByPhone(phone);
        if(Objects.isNull(userDO))
        {
            throw new BizException(ResponseCodeEnum.USER_NOT_FOUND);
        }
        FindUserByPhoneRespDTO res = FindUserByPhoneRespDTO.builder().id(userDO.getId())
                .password(userDO.getPassword())
                .build();
        return Response.success(res);
    }

    @Override
    public Response<?> updatePassword(UpdateUserPasswordReqDTO dto) {

        Long userId = LoginUserContextHolder.getUserId();
        UserDO u = UserDO.builder()
                .id(userId)
                .password(dto.getEncodePassword())
                .updateTime(LocalDateTime.now())
                .build();
        userDOMapper.updateByPrimaryKeySelective(u);
        return Response.success();
    }

    @Override
    public Response<FindUserByIdRespDTO> findUserById(FindUserByIdReqDTO findUserByIdReqDTO) {
        Long userId = findUserByIdReqDTO.getId();
        //最开始查缓存：
        FindUserByIdRespDTO cf = LOCAL_CACHE.getIfPresent(userId);
        if(Objects.nonNull(cf))
        {
            log.info("==> 命中了本地缓存；{}", cf);
            return Response.success(cf);
        }




        //缓存策略：先从redis中查出用户信息，查不到再查库然后写回

        String userInfoKey = RedisKeyConstants.buildUserInfoKey(userId);
        String userJson = (String) redisTemplate.opsForValue().get(userInfoKey);
        if(StringUtils.isNotBlank(userJson))
        {
//            Preconditions.checkArgument(!Objects.equals("null",userJson),
//                    ResponseCodeEnum.USER_NOT_FOUND.getErrorMessage());

            FindUserByIdRespDTO findUserByIdRespDTO
                    = JsonUtil.parseObjects(userJson, FindUserByIdRespDTO.class);
            if(Objects.nonNull(findUserByIdRespDTO))
            {
                LOCAL_CACHE.put(userId,findUserByIdRespDTO);
            }
            return Response.success(findUserByIdRespDTO);
        }

        UserDO userDO = userDOMapper.selectByPrimaryKey(userId);
        if(Objects.isNull(userDO))
        {
            taskExecutor.submit(()->{
                long expireSeconds = 60 + RandomUtil.randomInt(60);
                redisTemplate.opsForValue().set(userInfoKey,"null",expireSeconds, TimeUnit.SECONDS);

            });
            throw new BizException(ResponseCodeEnum.USER_NOT_FOUND);
        }
        FindUserByIdRespDTO f = FindUserByIdRespDTO.builder()
                .id(userId)
                .avatar(userDO.getAvatar())
                .nickName(userDO.getNickname())
                .introduction(userDO.getIntroduction())
                .build();

        taskExecutor.submit(()->{
            if(Objects.nonNull(f))
            {
                LOCAL_CACHE.put(userId,f);
            }
            long expireSeconds = 60*60*24 + RandomUtil.randomInt(60*60*24);
            redisTemplate.opsForValue()
                    .set(userInfoKey,JsonUtil.toJsonString(f),expireSeconds,TimeUnit.SECONDS);
        });

        return Response.success(f);
    }

    @Override
    public Response<List<FindUserByIdRespDTO>> findUserByIds(FindUserByIdsReqDTO findUserByIdsReqDTO) {

        List<Long> userIds = findUserByIdsReqDTO.getIds().stream().distinct().toList();
        if (userIds.isEmpty()) return Response.success(List.of());

        List<String> keys = userIds.stream().map(RedisKeyConstants::buildUserInfoKey).toList();

        List<Object> redisValues = redisTemplate.opsForValue().multiGet(keys);
        //过滤掉缓存的空数据
        if(CollUtil.isNotEmpty(redisValues))
        {
            redisValues = redisValues.stream().filter(Objects::nonNull).toList();
        }
        List<FindUserByIdRespDTO> ans = Lists.newArrayList();
        if(CollUtil.isNotEmpty(redisValues))
        {
            // 部分命中时还需加入从 MySQL 补查的用户，不能使用只读的 Stream.toList()。
            ans = redisValues.stream()
                    .map(value -> JsonUtil.parseObjects(String.valueOf(value), FindUserByIdRespDTO.class))
                    .filter(Objects::nonNull)
                    .collect(Collectors.toCollection(ArrayList::new));
        }

        if(CollUtil.size(userIds) == CollUtil.size(ans))
        {
            return Response.success(ans);
        }
        //如果不全，或者压根没有，就要从里面筛选出来id然后查库
        List<Long> idsNeedQuery = Lists.newArrayList();

        if(CollUtil.isNotEmpty(ans))
        {
            //转map，把没有的查出来，然后存在list里
            Map<Long,FindUserByIdRespDTO> m = ans.stream()
                    .collect(Collectors.toMap(FindUserByIdRespDTO::getId,p->p));
            for (Long userId : userIds) {
                if(!m.containsKey(userId))
                {
                    idsNeedQuery.add(userId);
                }
            }

        }else {
            idsNeedQuery = userIds;
        }
        //查库
        List<UserDO> userDOS = userDOMapper.selectUserByIds(idsNeedQuery);
        List<FindUserByIdRespDTO> l2 = null;
        if(CollUtil.isNotEmpty(userDOS))
        {
            l2 = userDOS.stream().map(u->FindUserByIdRespDTO.builder()
                    .id(u.getId())
                    .introduction(u.getIntroduction())
                    .avatar(u.getAvatar())
                    .nickName(u.getNickname())
                    .build()).toList();
            //使用pipeLine异步更新缓存，将原先不再缓存中的数据写入redis
            List<FindUserByIdRespDTO> l = l2;
            taskExecutor.submit(()->{

                Map<Long,FindUserByIdRespDTO> map = l.stream()
                        .collect(Collectors.toMap(FindUserByIdRespDTO::getId,p->p));
                redisTemplate.executePipelined(new SessionCallback<>() {
                    @Override
                    public Object execute(RedisOperations operations) throws DataAccessException {
                        for (UserDO userDO : userDOS) {
                            long expireSeconds = 60*60*24 + RandomUtil.randomInt(60*60*24);
                            Long id = userDO.getId();
                            String key = RedisKeyConstants.buildUserInfoKey(id);
                            String value = JsonUtil.toJsonString(map.get(id));
                            operations.opsForValue().set(key,value,expireSeconds,TimeUnit.SECONDS);
                        }
                        return null;
                    }
                });

            });
        }
        if(CollUtil.isNotEmpty(l2))
        {
            ans.addAll(l2);
        }


        return Response.success(ans);
    }
}
