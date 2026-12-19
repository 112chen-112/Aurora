package com.quanxiaoha.xiaohashu.user.relation.biz.service.Impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.RandomUtil;
import com.alibaba.nacos.shaded.com.google.common.base.Preconditions;
import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.framework.common.response.PageResponse;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.framework.common.util.DateUtil;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByIdRespDTO;
import com.quanxiaoha.xiaohashu.user.relation.biz.contants.MQConstants;
import com.quanxiaoha.xiaohashu.user.relation.biz.contants.RedisKeyConstant;
import com.quanxiaoha.xiaohashu.user.relation.biz.domain.dataobject.FansDO;
import com.quanxiaoha.xiaohashu.user.relation.biz.domain.dataobject.FollowingDO;
import com.quanxiaoha.xiaohashu.user.relation.biz.domain.mapper.FansDOMapper;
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
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Service;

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
    @Autowired
    private FansDOMapper fansDOMapper;
    @Resource(name = "taskExecutor")
    private ThreadPoolTaskExecutor taskExecutor;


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
                    List<FollowingDO> flist = followingDOMapper.selectByUserId(userId);
                    //构造args数组
                    Object[] args = buildLuaArgs(flist,ts);
                    redisTemplate.execute(s1,Collections.singletonList(followingRedisKey),args);
                    result = redisTemplate.execute(s,Collections.singletonList(followingRedisKey),fuId,ts,expireSeconds);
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
        rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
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

    private static Object[] buildLuaArgs(List<FollowingDO> flist, Long ts) {

        int n = 2*flist.size()+1;
        Object[] args = new Object[n];
        int idx = 0;
        for (FollowingDO f : flist) {
            args[idx] = DateUtil.LocalDateTime2Timestamp(f.getCreateTime());
            args[idx+1] = f.getFollowingUserId();
            idx += 2;
        }
        args[n - 1] = ts;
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
                .createTime(LocalDateTime.now())//何意味
                .build();

        Message<String> message = MessageBuilder
                .withPayload(JsonUtil.toJsonString(unfollowUserMqDTO)).build();
        String destination = MQConstants.TOPIC_FOLLOW_OR_UNFOLLOW+":"+MQConstants.TAG_UNFOLLOW;
        rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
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

    @Override
    public PageResponse<FindFollowingUserRspVO> findFollowingList(FindFollowingListReqVO findFollowingListReqVO) {
        Long userId = findFollowingListReqVO.getUserId();
        Integer pageNo = findFollowingListReqVO.getPageNo();
        String followRedisKey = RedisKeyConstant.buildUserFollowingKey(userId);
        //从redis中查zset关注列表的size
        Long total = redisTemplate.opsForZSet().zCard(followRedisKey);
        //每页十条数据
        long limit = 10;
        if(Objects.isNull(total))
        {
            throw new RuntimeException("redis异常，zcard查询结果为null");
        }
        // 返参
        List<FindFollowingUserRspVO> findFollowingUserRspVOS = null;

        if(total>0)
        {
            long totalPage = PageResponse.getTotalPage(total, limit);
            if(totalPage<pageNo)
            {
                //页码超出了总页数，直接返回
                return PageResponse.success(null,pageNo,total);
            }
            //查询的页码在总页码之内，使用ZREVANGEBYSCORE 按照score降序获取元素，并用limit字句实现分页
            long offset = (pageNo - 1) * limit;
            Set<Object> fUserIdSet = redisTemplate.opsForZSet().reverseRangeByScore(
                    followRedisKey, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, offset, limit);
            if(CollUtil.isNotEmpty(fUserIdSet))
            {
                //如果能查出来，就组织转成list并批量查库。
                List<Long> l = fUserIdSet.stream().map(o -> Long.valueOf(o.toString())).toList();
                List<FindUserByIdRespDTO> respDTOS = userRpcService.findUserByIds(l);
                if(CollUtil.isNotEmpty(respDTOS))
                {
                    findFollowingUserRspVOS = respDTOS.stream()
                            .map(d-> FindFollowingUserRspVO.builder()
                                    .avatar(d.getAvatar())
                                    .introduction(d.getIntroduction())
                                    .nickname(d.getNickName())
                                    .userId(d.getId())
                                    .build()).toList();
                }
            }

        }else {
//            缓存没有数据，查库。
            //查询数据库总的数据量
            long count = followingDOMapper.selectCountByUserId(userId);

            //计算一共多少页，超出页数则直接返回
            long totalPage = PageResponse.getTotalPage(count,limit);
            if(totalPage<pageNo||500<pageNo) return PageResponse.success(null,pageNo,total);
            //偏移量
            long offset = PageResponse.getOffset(pageNo,limit);
            //分页查询
            List<FollowingDO> followingDOS = followingDOMapper.selectPageListByUserId(userId, offset, limit);
            //总记录数复制给total
            total = count;//这里应当是方便前端根据total确定请求的offset

            if(CollUtil.isNotEmpty(followingDOS))
            {
                //提取所有的id到list
                List<Long> ids = followingDOS.stream().map(FollowingDO::getFollowingUserId).toList();
                //去user的rpc服务里面把ids换成返回的vo
                findFollowingUserRspVOS = rpcUserServiceAndDTO2VO(ids);
                //异步写redis同步followUser缓存信息
                taskExecutor.submit(()->syncFollowingList2Redis(userId));

            }
        }

        return PageResponse.success(findFollowingUserRspVOS,pageNo,total);

    }

    /**
     * 重建用户关注zset
     * @param userId
     */
    private void syncFollowingList2Redis(Long userId) {

        List<FollowingDO> followingDOS = followingDOMapper.selectByUserId(userId);
        if(CollUtil.isNotEmpty(followingDOS))
        {
            String key = RedisKeyConstant.buildUserFollowingKey(userId);
            long expireSeconds = 60*24*60+RandomUtil.randomInt(60*24*60);
            Object[] luaArgs = buildLuaArgs(followingDOS,expireSeconds);
            DefaultRedisScript<Long> s = new DefaultRedisScript<>();
            s.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/follow_batch_add_and_expire.lua")));
            s.setResultType(Long.class);
            redisTemplate.execute(s,Collections.singletonList(key),luaArgs);
        }

    }

    /**
     * 通过用户id批量去用户服务查具体信息
     * @param ids 用户id数组
     * @return
     */
    private List<FindFollowingUserRspVO> rpcUserServiceAndDTO2VO(List<Long> ids) {
        List<FindUserByIdRespDTO> userByIdRespDTOS = userRpcService.findUserByIds(ids);

        return userByIdRespDTOS.stream().map(
                        dto -> FindFollowingUserRspVO
                                .builder()
                                .userId(dto.getId())
                                .avatar(dto.getAvatar())
                                .introduction(dto.getIntroduction())
                                .nickname(dto.getNickName()).build())
                .toList();

    }

    @Override
    public PageResponse<FindFansUserRspVO> findFansList(FindFansListReqVO findFansListReqVO) {

        Long userId = findFansListReqVO.getUserId();

        Integer pageNo = findFansListReqVO.getPageNo();

        String fanListRedisKey = RedisKeyConstant.buildUserFansKey(userId);

        Long total = redisTemplate.opsForZSet().zCard(fanListRedisKey);
        Preconditions.checkArgument(Objects.nonNull(total),"redisZCARD查询异常！");
        //一页十条
        Long limit = 10L;
        // 返参
        List<FindFansUserRspVO> findFansUserRspVOS = null;
        if(total>0)
        {
            //意味着有缓存
            //计算缓存中的数据有多少页
            Long totalPage = PageResponse.getTotalPage(total,limit);
            //页数不够就直接返回
            if(pageNo>totalPage) return PageResponse.success(null,pageNo,total);
            //如果页数足够，就查询出来然后查库返回
            Set<Object> fanIds = redisTemplate.opsForZSet()
                    .reverseRangeByScore(fanListRedisKey, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY);
            if(CollUtil.isNotEmpty(fanIds))
            {
                List<Long> userIds = fanIds.stream().map(obj->Long.valueOf(obj.toString())).toList();
                //查库并转为VO
                findFansUserRspVOS = rpcUserServiceAndCountServiceAndDTO2VO(userIds, findFansUserRspVOS);
            }

        }
        else {
            //没有缓存
            //先查记录总量，如果记录总量的页数也不够查询的页数

            total = fansDOMapper.selectCountByUserId(userId);
            long  totalPage = PageResponse.getTotalPage(total,limit);
            if(totalPage<pageNo) return PageResponse.success(null,pageNo,totalPage);
            long offset = PageResponse.getOffset(pageNo,limit);
            List<FansDO> fansDOS = fansDOMapper.selectPageListByUserId(userId, offset, limit);

            if(CollUtil.isNotEmpty(fansDOS))
            {
                List<Long> userIds = fansDOS.stream().map(FansDO::getFansUserId).toList();
                findFansUserRspVOS = rpcUserServiceAndCountServiceAndDTO2VO(userIds,findFansUserRspVOS);
                taskExecutor.submit(()->syncFanList2Redis(userId));

            }
        }
        return PageResponse.success(findFansUserRspVOS,pageNo,total);
    }

    /**
     * 将用户的粉丝数据批量加载到redis中
     * @param userId
     */
    private void syncFanList2Redis(Long userId) {

        List<FansDO> fansDOS = fansDOMapper.select5000FansByUserId(userId);
        String key = RedisKeyConstant.buildUserFansKey(userId);
        if(CollUtil.isNotEmpty(fansDOS))
        {
            long ts = 60*24*60+RandomUtil.randomInt(60*24*60);
            Object[] args = buildFansZsetLuaArgs(fansDOS,ts);
            DefaultRedisScript<Long> script = new DefaultRedisScript<>();
            script.setResultType(Long.class);
            script.setScriptSource(new ResourceScriptSource(
                    new ClassPathResource("/lua/follow_batch_add_and_expire.lua")));
            redisTemplate.execute(script,Collections.singletonList(key),args);
        }

    }

    private Object[] buildFansZsetLuaArgs(List<FansDO> fansDOS,Long ts) {
        int n = 2*fansDOS.size()+1;
        Object[] args = new Object[n];
        int idx = 0;
        for (FansDO f : fansDOS) {
            args[idx] = DateUtil.LocalDateTime2Timestamp(f.getCreateTime());
            args[idx+1] = f.getFansUserId();
            idx += 2;
        }
        args[n - 1] = ts;
        return args;
    }

    private List<FindFansUserRspVO> rpcUserServiceAndCountServiceAndDTO2VO(List<Long> userIds, List<FindFansUserRspVO> findFansUserRspVOS) {

        // RPC: 批量查询用户信息
        List<FindUserByIdRespDTO> findUserByIdRspDTOS = userRpcService.findUserByIds(userIds);

        // TODO RPC: 批量查询用户的计数数据（笔记总数、粉丝总数）

        // 若不为空，DTO 转 VO
        if (CollUtil.isNotEmpty(findUserByIdRspDTOS)) {
            findFansUserRspVOS = findUserByIdRspDTOS.stream()
                    .map(dto -> FindFansUserRspVO.builder()
                            .userId(dto.getId())
                            .avatar(dto.getAvatar())
                            .nickname(dto.getNickName())
                            .noteTotal(0L) // TODO: 这块的数据暂无，后续补充
                            .fansTotal(0L) // TODO: 这块的数据暂无，后续补充
                            .build())
                    .toList();
        }
        return findFansUserRspVOS;

    }
}
