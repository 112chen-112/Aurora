package com.quanxiaoha.xiaohashu.count.biz.consumer;


import com.github.phantomthief.collection.BufferTrigger;
import com.quanxiaoha.framework.common.util.JsonUtil;

import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.constants.RedisKeyConstant;
import com.quanxiaoha.xiaohashu.count.biz.enums.FollowUnfollowTypeEnum;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.CountFollowUnfollowMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Component
@RocketMQMessageListener(consumerGroup = "xiaohashu_group_"+ MQConstants.TOPIC_COUNT_FANS,
        topic = MQConstants.TOPIC_COUNT_FANS
)
@Slf4j
public class CountFansConsumer implements RocketMQListener<String> {

    @Resource
    private RedisTemplate<String,Object> redisTemplate;

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    private BufferTrigger<String> bufferTrigger = BufferTrigger.<String>batchBlocking()
            .bufferSize(50000)
            .batchSize(1000)
            .linger(Duration.ofSeconds(1))
            .setConsumerEx(this::consumeMessage)
            .build();


    @Override
    public void onMessage(String body) {
        log.info("## 消费到了 MQ 【计数: 关注数】, {}...", body);
        bufferTrigger.enqueue(body);
    }

    private void consumeMessage(List<String> bodies)
    {
        log.info("==> 聚合消息, size: {}", bodies.size());
        log.info("==> 聚合消息, {}", JsonUtil.toJsonString(bodies));

        //bufferTrigger 聚合之后的消息是List<String> 需要转换为相应的dto
        List<CountFollowUnfollowMqDTO> list = bodies.stream()
                .map(body->JsonUtil.parseObjects(body, CountFollowUnfollowMqDTO.class))
                .toList();
        //聚合得到的操作是针对非常多个用户的，必须做好统计,这里先按用户进行分组
        Map<Long,List<CountFollowUnfollowMqDTO>> groupMap = list.stream()
                .collect(Collectors.groupingBy(CountFollowUnfollowMqDTO::getTargetUserId));
        Map<Long,Integer> countMap = new HashMap<>();

        for (Map.Entry<Long, List<CountFollowUnfollowMqDTO>> e : groupMap.entrySet()) {
            Long targetUserId = e.getKey();
            List<CountFollowUnfollowMqDTO> l = e.getValue();
            int finalCount = 0;
            for (CountFollowUnfollowMqDTO dto : l) {
                Integer type = dto.getType();
                FollowUnfollowTypeEnum typeEnum = FollowUnfollowTypeEnum.valueOf(type);
                if(Objects.isNull(typeEnum)) continue;
                switch (typeEnum) {
                    case FOLLOW -> finalCount++;
                    case UNFOLLOW -> finalCount--;
                }
            }
            countMap.put(targetUserId,finalCount);
        }
        log.info("## 聚合后的计数数据: {}", JsonUtil.toJsonString(countMap));

        countMap.forEach((k,v)->{
            String redisKey = RedisKeyConstant.buildCountUserKey(k);
            boolean isExist = redisTemplate.opsForHash().hasKey(redisKey,RedisKeyConstant.FIELD_FANS_TOTAL);
            if(isExist)
            {
                redisTemplate.opsForHash().increment(redisKey,RedisKeyConstant.FIELD_FANS_TOTAL,v);
            }
        });

        //发送MQ，落库
        String destination = MQConstants.TOPIC_COUNT_FANS_2_DB;
        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(countMap)).build();
        rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【计数服务：粉丝数入库】MQ 发送成功，SendResult: {}", sendResult);
            }
            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【计数服务：粉丝数入库】MQ 发送异常: ", throwable);
            }
        });
    }


}
