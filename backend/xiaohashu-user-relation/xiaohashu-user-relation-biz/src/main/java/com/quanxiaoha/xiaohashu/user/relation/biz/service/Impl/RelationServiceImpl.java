package com.quanxiaoha.xiaohashu.user.relation.biz.service.Impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.RandomUtil;
import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.framework.common.response.PageResponse;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.framework.common.util.DateUtil;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByIdRespDTO;
import com.quanxiaoha.xiaohashu.user.relation.biz.contants.MQConstants;
import com.quanxiaoha.xiaohashu.user.relation.biz.contants.RedisKeyConstant;
import com.quanxiaoha.xiaohashu.user.relation.biz.domain.dataobject.FollowingDO;
import com.quanxiaoha.xiaohashu.user.relation.biz.domain.mapper.FollowingDOMapper;
import com.quanxiaoha.xiaohashu.user.relation.biz.enums.LuaResultEnum;
import com.quanxiaoha.xiaohashu.user.relation.biz.enums.ResponseCodeEnum;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.dto.FollowUserMqDTO;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.dto.UnfollowUserMqDTO;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.vo.*;
import com.quanxiaoha.xiaohashu.user.relation.biz.rpc.UserRpcService;
import com.quanxiaoha.xiaohashu.user.relation.biz.service.RelationService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.*;


@Slf4j
@Service
public class RelationServiceImpl implements RelationService {


    @Resource
    private UserRpcService userRpcService;
    @Resource
    private RedisTemplate<String, Object> redisTemplate;
    @Autowired
    private FollowingDOMapper followingDOMapper;

    @Resource
    private RocketMQTemplate rocketMQTemplate;
    @Resource
    private JdbcTemplate db;


    @Override
    public Response<?> follow(FollowUserReqVO followUserReqVO) {
        Long userId = LoginUserContextHolder.getUserId();
        Long fuId = followUserReqVO.getFollowUserId();

        if(Objects.equals(userId,fuId))
        {
            throw new BizException(ResponseCodeEnum.CANT_FOLLOW_YOUR_SELF);
        }
        //校验：关注用户是否存在 关注是否已达上限
        FindUserByIdRespDTO u = userRpcService.findUserById(fuId);
        if(Objects.isNull(u))
        {
            throw new BizException(ResponseCodeEnum.FOLLOW_USER_NOT_EXISTED);
        }
        //redis保存关注信息
        String followingRedisKey = RedisKeyConstant.buildUserFollowingKey(userId);
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/follow_check_and_add.lua")));
        script.setResultType(Long.class);
        LocalDateTime now = LocalDateTime.now();
        Long ts = DateUtil.LocalDateTime2Timestamp(now);
        //执行脚本获得result
        Long result = redisTemplate.execute(script, Collections.singletonList(followingRedisKey),fuId,ts);

        LuaResultEnum luaResultEnum = LuaResultEnum.valueOf(result);
        if(Objects.isNull(luaResultEnum))
        {
            throw new RuntimeException("Lua脚本返回值错误！");
        }
        //处理不同result的情况（此处result已经失效，可以重复赋值利用
        switch (luaResultEnum)
        {
            //zset不存在的情况
            case ZSET_NOT_EXIST:
            {
                long expireSeconds = 60*60*24 + RandomUtil.randomInt(60*60*24);
                //查询出所有的关注
                List<FollowingDO> followingDOS = followingDOMapper.selectByUserId(userId);
                //添加一个关注的用户
                DefaultRedisScript<Long> s = new DefaultRedisScript<>();
                s.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/follow_add_and_expire.lua")));
                s.setResultType(Long.class);

                //添加一批关注的用户
                DefaultRedisScript<Long> s1 = new DefaultRedisScript<>();
                s1.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/follow_batch_add_and_expire.lua")));
                s1.setResultType(Long.class);

                if (CollUtil.isEmpty(followingDOS)) {
                    //如果记录为空 那调用脚本直接添加一个人
                    result = redisTemplate.execute(s,Collections.singletonList(followingRedisKey),fuId,ts,expireSeconds);

                } else { // 若记录不为空，则将关注关系数据全量同步到 Redis 中，并设置过期时间；
                    Object[] args = buildLuaArgs(followingDOS,expireSeconds);
                    redisTemplate.execute(s1, Collections.singletonList(followingRedisKey), args);
                    result = redisTemplate.execute(script, Collections.singletonList(followingRedisKey), fuId, ts);
                }
                checkLuaScriptResult(result);
                break;
            }
            //关注数上限的情况
            case FOLLOW_LIMIT:
            {
                throw new BizException(ResponseCodeEnum.FOLLOWING_COUNT_LIMIT);
            }
            //目标用户已经关注的情况
            case ALREADY_FOLLOWED:
            {
                throw new BizException(ResponseCodeEnum.ALREADY_FOLLOWED);
            }

        }

        String destination = MQConstants.TOPIC_FOLLOW_OR_UNFOLLOW + ":" + MQConstants.TAG_FOLLOW;
        FollowUserMqDTO followUserMqDTO = FollowUserMqDTO
                .builder().followUserId(fuId).userId(userId).createTime(now).build();
        log.info("==> 开始发送关注操作 MQ, 消息体: {}", followUserMqDTO);
        //MQ异步写库
        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(followUserMqDTO)).build();
        rocketMQTemplate.asyncSendOrderly(destination, message, userId + ":" + fuId, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> MQ 发送异常: ", throwable);
            }
        });

        return Response.success();
    }

    /**
     * 检查关注用户的Lua脚本的
     * @param result
     */
    private void checkLuaScriptResult(Long result) {
        LuaResultEnum luaResultEnum;
        if((luaResultEnum = LuaResultEnum.valueOf(result)) == null)
        {
            throw new RuntimeException("Lua脚本返回类型错误");
        }
        switch (luaResultEnum) {
            case FOLLOW_LIMIT -> throw new BizException(ResponseCodeEnum.FOLLOWING_COUNT_LIMIT);
            case ALREADY_FOLLOWED -> throw new BizException(ResponseCodeEnum.ALREADY_FOLLOWED);
        }
    }

    private static Object[] buildLuaArgs(List<FollowingDO> flist, Long expireSeconds) {

        int n = 2*flist.size()+1;
        Object[] args = new Object[n];
        int idx = 0;
        for (FollowingDO f : flist) {
            args[idx] = DateUtil.LocalDateTime2Timestamp(f.getCreateTime());
            args[idx+1] = f.getFollowingUserId();
            idx += 2;
        }
        args[n - 1] = expireSeconds;
        return args;
    }

    @Override
    public Response<?> unfollow(UnfollowUserReqVO unfollowUserReqVO) {

        Long unfollowUserId = unfollowUserReqVO.getUnfollowUserId();
        Long userId = LoginUserContextHolder.getUserId();
        if(Objects.equals(userId,unfollowUserId))
        {
            throw new BizException(ResponseCodeEnum.CANT_UNFOLLOW_YOUR_SELF);
        }
        FindUserByIdRespDTO u = userRpcService.findUserById(unfollowUserId);
        if(Objects.isNull(u))
        {
            throw new BizException(ResponseCodeEnum.FOLLOW_USER_NOT_EXISTED);
        }
        //此处不应当查zset，交给后面lua脚本处理即可
//        String followUserKey = RedisKeyConstant.buildUserFollowingKey(userId);
//        Double score = redisTemplate.opsForZSet().score(followUserKey,unfollowUserId);
//        if(Objects.isNull(score))
//        {
//            throw new BizException(ResponseCodeEnum.NOT_FOLLOWED);
//        }

        String followRedisKey = RedisKeyConstant.buildUserFollowingKey(userId);
        //执行脚本
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        // Lua 脚本路径
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/unfollow_check_and_delete.lua")));
        // 返回值类型
        script.setResultType(Long.class);

        // 执行 Lua 脚本，拿到返回结果
        Long result = redisTemplate.execute(script, Collections.singletonList(followRedisKey), unfollowUserId);
        LuaResultEnum luaResultEnum = LuaResultEnum.valueOf(result);
        if(Objects.isNull(luaResultEnum))
        {
            throw new RuntimeException("lua返回值错误");
        }
        long expireSeconds = 60*60*24 + RandomUtil.randomInt(60*60*24);
        switch (luaResultEnum) {
            //如果zset关注列表不存在
            case ZSET_NOT_EXIST:{
                //不存在则查数据库
                List<FollowingDO> followingDOS = followingDOMapper.selectByUserId(userId);
                if (CollUtil.isEmpty(followingDOS)) {
                    throw new BizException(ResponseCodeEnum.NOT_FOLLOWED);
                }
                //构建lua args
                Object[] args = buildLuaArgs(followingDOS,expireSeconds);
                DefaultRedisScript<Long> script3 = new DefaultRedisScript<>();
                script3.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/follow_batch_add_and_expire.lua")));
                script3.setResultType(Long.class);
                //批量添加用户的关注记录
                redisTemplate.execute(script3, Collections.singletonList(followRedisKey), args);
                //然后再执行一次从zset中删除关注的脚本
                result= redisTemplate.execute(script, Collections.singletonList(followRedisKey), unfollowUserId);
                // 再次校验结果
                if (Objects.equals(result, LuaResultEnum.NOT_FOLLOWED.getCode())||Objects.equals(result,LuaResultEnum.ZSET_NOT_EXIST.getCode())) {
                    throw new BizException(ResponseCodeEnum.NOT_FOLLOWED);
                }
                break;
            }
            //如果根本没关注
            case NOT_FOLLOWED:{
                throw new BizException(ResponseCodeEnum.NOT_FOLLOWED);
            }
        }


        UnfollowUserMqDTO unfollowUserMqDTO = UnfollowUserMqDTO
                .builder()
                .unfollowUserId(unfollowUserId)
                .userId(userId)
                .createTime(LocalDateTime.now())
                .build();

        Message<String> message = MessageBuilder
                .withPayload(JsonUtil.toJsonString(unfollowUserMqDTO)).build();
        String destination = MQConstants.TOPIC_FOLLOW_OR_UNFOLLOW+":"+MQConstants.TAG_UNFOLLOW;
        rocketMQTemplate.asyncSendOrderly(destination, message, userId + ":" + unfollowUserId, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> MQ 发送异常: ", throwable);
            }
        });
        return Response.success();
    }

    // 分页数据以 MySQL 已提交的两张关系表为准。关注状态总是相对当前查看者。
    @Override
    public PageResponse<FindFollowingUserRspVO> findFollowingList(FindFollowingListReqVO request) {
        Long viewer = LoginUserContextHolder.getUserId();
        int page = Math.max(1, request.getPageNo());
        long total = db.queryForObject("""
                SELECT COUNT(*) FROM t_following f JOIN t_user u ON u.id=f.following_user_id
                WHERE f.user_id=? AND u.status=0 AND u.is_deleted=0
                """, Long.class, request.getUserId());
        var rows = db.query("""
                SELECT u.id,u.nickname,u.avatar,u.introduction,
                       EXISTS(SELECT 1 FROM t_following v WHERE v.user_id=? AND v.following_user_id=u.id) AS followed
                FROM t_following f JOIN t_user u ON u.id=f.following_user_id
                WHERE f.user_id=? AND u.status=0 AND u.is_deleted=0
                ORDER BY f.create_time DESC,f.id DESC LIMIT 10 OFFSET ?
                """, (rs, i) -> FindFollowingUserRspVO.builder()
                .userId(rs.getLong("id")).nickname(rs.getString("nickname")).avatar(rs.getString("avatar"))
                .introduction(rs.getString("introduction")).following(rs.getBoolean("followed")).build(),
                viewer, request.getUserId(), PageResponse.getOffset(page, 10));
        return PageResponse.success(rows, page, total);
    }

    @Override
    public PageResponse<FindFansUserRspVO> findFansList(FindFansListReqVO request) {
        Long viewer = LoginUserContextHolder.getUserId();
        int page = Math.max(1, request.getPageNo());
        long total = db.queryForObject("""
                SELECT COUNT(*) FROM t_fans f JOIN t_user u ON u.id=f.fans_user_id
                WHERE f.user_id=? AND u.status=0 AND u.is_deleted=0
                """, Long.class, request.getUserId());
        var rows = db.query("""
                SELECT u.id,u.nickname,u.avatar,
                       EXISTS(SELECT 1 FROM t_following v WHERE v.user_id=? AND v.following_user_id=u.id) AS followed,
                       (SELECT COUNT(*) FROM t_fans x WHERE x.user_id=u.id) AS fans,
                       (SELECT COUNT(*) FROM t_note n WHERE n.creator_id=u.id AND n.status=1 AND n.visible=0) AS notes
                FROM t_fans f JOIN t_user u ON u.id=f.fans_user_id
                WHERE f.user_id=? AND u.status=0 AND u.is_deleted=0
                ORDER BY f.create_time DESC,f.id DESC LIMIT 10 OFFSET ?
                """, (rs, i) -> FindFansUserRspVO.builder()
                .userId(rs.getLong("id")).nickname(rs.getString("nickname")).avatar(rs.getString("avatar"))
                .fansTotal(rs.getLong("fans")).noteTotal(rs.getLong("notes")).following(rs.getBoolean("followed")).build(),
                viewer, request.getUserId(), PageResponse.getOffset(page, 10));
        return PageResponse.success(rows, page, total);
    }
}
