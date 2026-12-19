package com.quanxiaoha.xiaohashu.count.biz.consumer;


import com.alibaba.nacos.shaded.com.google.common.util.concurrent.RateLimiter;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.constants.RedisKeyConstant;
import com.quanxiaoha.xiaohashu.count.biz.enums.FollowUnfollowTypeEnum;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.CountFollowUnfollowMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
@RocketMQMessageListener(consumerGroup = "xiaohashu_group_" + MQConstants.TOPIC_COUNT_FOLLOWING
,topic = MQConstants.TOPIC_COUNT_FOLLOWING)
@Slf4j
public class CountFollowingConsumer implements RocketMQListener<String> {

    //这里的场景其实是多key多写，QPS虽然高但是可以被多redis实例分散承担，而fan则是热点Key问题
//    RateLimiter rateLimiter = RateLimiter.create(1000);

    @Resource
    private RedisTemplate<String,Object> redisTemplate;

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    @Override
    public void onMessage(String body) {


        log.info("## 消费到了 MQ 【计数: 关注数】, {}...", body);
        if (StringUtils.isBlank(body)) return;
        CountFollowUnfollowMqDTO dto = JsonUtil.parseObjects(body, CountFollowUnfollowMqDTO.class);
        if(Objects.isNull(dto)) return;

        Long userId = dto.getUserId();
        FollowUnfollowTypeEnum typeEnum = FollowUnfollowTypeEnum.valueOf(dto.getType());
        if(Objects.isNull(typeEnum)) return;
        String key = RedisKeyConstant.buildCountUserKey(userId);
        boolean isExist = redisTemplate.opsForHash().hasKey(key, RedisKeyConstant.FIELD_FOLLOWING_TOTAL);
        int count = 0;
        switch (typeEnum) {
            case FOLLOW -> count = 1;
            case UNFOLLOW -> count = -1;
        }
        if(isExist)
        {
            redisTemplate.opsForHash().increment(key,RedisKeyConstant.FIELD_FOLLOWING_TOTAL,count);
        }
        // 构建消息对象
        Message<String> message = MessageBuilder.withPayload(body)
                .build();

        // 异步发送 MQ 消息
        rocketMQTemplate.asyncSend(MQConstants.TOPIC_COUNT_FOLLOWING_2_DB, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【计数服务：关注数入库】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【计数服务：关注数入库】MQ 发送异常: ", throwable);
            }
        });



    }
}
