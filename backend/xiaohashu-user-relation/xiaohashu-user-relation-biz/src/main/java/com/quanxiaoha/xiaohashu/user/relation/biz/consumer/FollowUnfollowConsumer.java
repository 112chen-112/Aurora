package com.quanxiaoha.xiaohashu.user.relation.biz.consumer;


import com.alibaba.nacos.shaded.com.google.common.util.concurrent.RateLimiter;
import com.quanxiaoha.framework.common.util.DateUtil;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.user.relation.biz.contants.MQConstants;
import com.quanxiaoha.xiaohashu.user.relation.biz.contants.RedisKeyConstant;
import com.quanxiaoha.xiaohashu.user.relation.biz.domain.dataobject.FansDO;
import com.quanxiaoha.xiaohashu.user.relation.biz.domain.dataobject.FollowingDO;
import com.quanxiaoha.xiaohashu.user.relation.biz.domain.mapper.FansDOMapper;
import com.quanxiaoha.xiaohashu.user.relation.biz.domain.mapper.FollowingDOMapper;
import com.quanxiaoha.xiaohashu.user.relation.biz.enums.FollowUnfollowTypeEnum;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.dto.CountFollowUnfollowMqDTO;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.dto.FollowUserMqDTO;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.dto.UnfollowUserMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.spring.annotation.ConsumeMode;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Objects;

@Component
@Slf4j
@RocketMQMessageListener(consumerGroup = "xiaohashu_group_"+MQConstants.TOPIC_FOLLOW_OR_UNFOLLOW
        ,topic = MQConstants.TOPIC_FOLLOW_OR_UNFOLLOW,
        consumeMode = ConsumeMode.ORDERLY
)
public class FollowUnfollowConsumer implements RocketMQListener<Message> {

    @Resource
    private FollowingDOMapper followingDOMapper;
    @Resource
    private FansDOMapper fansDOMapper;
    @Resource
    private TransactionTemplate transactionTemplate;
    @Resource
    private RateLimiter rateLimiter;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Resource
    private RocketMQTemplate rocketMQTemplate;


    @Override
    public void onMessage(Message message) {
        String bodyJsonStr = new String(message.getBody());
        String tag = message.getTags();
        log.info("==> FollowUnfollowConsumer 消费了消息 {}, tags: {}", bodyJsonStr, tag);

        if(Objects.equals(tag,MQConstants.TAG_FOLLOW))
        {
            handleFollowMessage(bodyJsonStr);
        }else {
            handleUnfollowMessage(bodyJsonStr);
        }
    }

    private void handleUnfollowMessage(String bodyJsonStr) {

        UnfollowUserMqDTO unfollowUserMqDTO = JsonUtil.parseObjects(bodyJsonStr, UnfollowUserMqDTO.class);
        if(Objects.isNull(unfollowUserMqDTO)) return;
        Long userId = unfollowUserMqDTO.getUserId();
        Long unfollowUserId = unfollowUserMqDTO.getUnfollowUserId();


        boolean isSuccess = Boolean.TRUE.equals(transactionTemplate.execute(status ->
        {
            try {
//                FollowingDO f = FollowingDO.builder().userId(userId).followingUserId(unfollowUserId).build();
                int count = followingDOMapper.deleteByUserIdAndFollowingUserId(userId,unfollowUserId);
                if(count>0) fansDOMapper.deleteByUserIdAndFansUserId(unfollowUserId,userId);
                return true;
            }catch (Exception e)
            {
                status.setRollbackOnly();
                log.error("", e);
            }
            return false;
        }));

        //数据库删除成功，修改fans缓存
        if(isSuccess)
        {
            String k = RedisKeyConstant.buildUserFansKey(unfollowUserId);
            redisTemplate.opsForZSet().remove(k,userId);
        }

        CountFollowUnfollowMqDTO countFollowUnfollowMqDTO = CountFollowUnfollowMqDTO
                .builder().targetUserId(unfollowUserId).userId(userId).type(FollowUnfollowTypeEnum.Unfollow.getCode()).build();

        sendMQ(countFollowUnfollowMqDTO);

    }

    private void handleFollowMessage(String bodyJsonStr) {

        FollowUserMqDTO followUserMqDTO
                = JsonUtil.parseObjects(bodyJsonStr, FollowUserMqDTO.class);

        if(Objects.isNull(followUserMqDTO)) return;
        Long userId = followUserMqDTO.getUserId();
        Long followUserId = followUserMqDTO.getFollowUserId();
        LocalDateTime createTime = followUserMqDTO.getCreateTime();
        if(createTime == null) return;
        rateLimiter.acquire();
        boolean isSuccess = Boolean.TRUE.equals(
                transactionTemplate.execute(status -> {
                    //关注成功要在粉丝表，关注表各插一条数据
                    try {
                        FollowingDO followingDO = FollowingDO
                                .builder()
                                .createTime(createTime)
                                .followingUserId(followUserId)
                                .userId(userId)
                                .build();
                        FansDO fansDO = FansDO
                                .builder()
                                .createTime(createTime)
                                .fansUserId(userId)
                                .userId(followUserId)
                                .build();
                        followingDOMapper.insert(followingDO);
                        fansDOMapper.insert(fansDO);
                        return true;
                    }catch (Exception ex)
                    {
                        status.setRollbackOnly();
                        log.error("", ex);
                    }
                    return false;
                }
                ));
        log.info("## 数据库添加记录结果：{}", isSuccess);
        //添加
        String fanUserKey = RedisKeyConstant.buildUserFansKey(followUserId);
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(
                new ClassPathResource("/lua/follow_check_and_update_fans_zset.lua")));
        script.setResultType(Long.class);
        long ts = DateUtil.LocalDateTime2Timestamp(followUserMqDTO.getCreateTime());
        redisTemplate.execute(script, Collections.singletonList(fanUserKey),userId,ts);

        //在数据库和redis都更新完成之后，发送MQ给计数服务，统计粉丝数量 和 关注 数量
        CountFollowUnfollowMqDTO countFollowUnfollowMqDTO = CountFollowUnfollowMqDTO
                .builder().targetUserId(followUserId).userId(userId)
                .type(FollowUnfollowTypeEnum.Follow.getCode()).build();

        sendMQ(countFollowUnfollowMqDTO);

    }

    private void sendMQ(CountFollowUnfollowMqDTO countFollowUnfollowMqDTO) {

        org.springframework.messaging.Message<String> message = MessageBuilder
                .withPayload(JsonUtil.toJsonString(countFollowUnfollowMqDTO))
                .build();

        rocketMQTemplate.asyncSend(MQConstants.TOPIC_COUNT_FOLLOWING, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【计数服务：关注数】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【计数服务：关注数】MQ 发送异常: ", throwable);
            }
        });

        rocketMQTemplate.asyncSend(MQConstants.TOPIC_COUNT_FANS, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【计数服务：粉丝数】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【计数服务：粉丝数】MQ 发送异常: ", throwable);
            }
        });


    }
}
