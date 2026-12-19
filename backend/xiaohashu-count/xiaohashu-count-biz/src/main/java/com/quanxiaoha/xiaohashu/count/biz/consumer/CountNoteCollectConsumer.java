package com.quanxiaoha.xiaohashu.count.biz.consumer;

import com.github.phantomthief.collection.BufferTrigger;
import com.google.common.collect.Lists;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.constants.RedisKeyConstant;
import com.quanxiaoha.xiaohashu.count.biz.enums.CollectUncollectTypeEnum;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.AggregationCountCollectUnCollectNoteMqDTO;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.CollectUnCollectNoteMqDTO;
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
@RocketMQMessageListener(consumerGroup = "xiaohashu_group_" + MQConstants.TOPIC_COUNT_NOTE_COLLECT, // Group 组
        topic = MQConstants.TOPIC_COUNT_NOTE_COLLECT // 主题 Topic
)
@Slf4j
public class CountNoteCollectConsumer implements RocketMQListener<String> {

    @Resource
    private RedisTemplate<String, Object> redisTemplate;
    @Resource
    private RocketMQTemplate rocketMQTemplate;

    private final BufferTrigger<String> bufferTrigger = BufferTrigger.<String>batchBlocking().bufferSize(50000)
            .batchSize(1000).setConsumerEx(this::consumeMessage).linger(Duration.ofSeconds(1)).build();

    @Override
    public void onMessage(String s) {
        bufferTrigger.enqueue(s);

    }

    private void consumeMessage(List<String> bodies) {
        log.info("==> 【笔记收藏数】聚合消息, size: {}", bodies.size());
        log.info("==> 【笔记收藏数】聚合消息, {}", JsonUtil.toJsonString(bodies));

        List<CollectUnCollectNoteMqDTO> list
                = bodies.stream().map(body->JsonUtil.parseObjects(body,CollectUnCollectNoteMqDTO.class)).toList();

        Map<Long,List<CollectUnCollectNoteMqDTO>> m = list.stream()
                .collect(Collectors.groupingBy(CollectUnCollectNoteMqDTO::getNoteId));

        List<AggregationCountCollectUnCollectNoteMqDTO> countList = Lists.newArrayList();

        for (Map.Entry<Long, List<CollectUnCollectNoteMqDTO>> e : m.entrySet()) {
            Long noteId = e.getKey();
            var l = e.getValue();
            Long creatorId = l.get(0).getNoteCreatorId();
            int count = 0;
            for (CollectUnCollectNoteMqDTO dto : l) {
                count+= Objects.equals(dto.getStatus(), CollectUncollectTypeEnum.COLLECT.getCode())?1:-1;
            }
            AggregationCountCollectUnCollectNoteMqDTO dto = AggregationCountCollectUnCollectNoteMqDTO.builder()
                    .count(count)
                    .noteId(noteId)
                    .creatorId(creatorId).build();

            countList.add(dto);
        }

        log.info("## 【笔记收藏数】聚合后的计数数据: {}", JsonUtil.toJsonString(countList));

        countList.forEach(item->{
            Long userId = item.getCreatorId();
            Long noteId = item.getNoteId();
            String countUserRedisKey = RedisKeyConstant.buildCountUserKey(userId);
            String countNoteRedisKey = RedisKeyConstant.buildCountNoteKey(noteId);
            Integer count = item.getCount();
            if(redisTemplate.hasKey(countUserRedisKey))
            {
                redisTemplate.opsForHash().increment(countUserRedisKey,RedisKeyConstant.FIELD_COLLECT_TOTAL,count);
            }
            if(redisTemplate.hasKey(countNoteRedisKey))
            {
                redisTemplate.opsForHash().increment(countNoteRedisKey,RedisKeyConstant.FIELD_COLLECT_TOTAL,count);
            }

        });

        // 发送 MQ, 笔记收藏数据落库
        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(countList))
                .build();

        // 异步发送 MQ 消息
        rocketMQTemplate.asyncSend(MQConstants.TOPIC_COUNT_NOTE_COLLECT_2_DB, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【计数服务：笔记收藏数入库】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【计数服务：笔记收藏数入库】MQ 发送异常: ", throwable);
            }
        });
    }
}
