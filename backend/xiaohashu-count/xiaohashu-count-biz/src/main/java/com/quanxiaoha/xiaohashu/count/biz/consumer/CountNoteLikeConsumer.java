package com.quanxiaoha.xiaohashu.count.biz.consumer;

import com.alibaba.nacos.shaded.com.google.common.collect.Lists;
import com.github.phantomthief.collection.BufferTrigger;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.constants.RedisKeyConstant;
import com.quanxiaoha.xiaohashu.count.biz.enums.LikeUnlikeTypeEnum;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.AggregationCountLikeUnlikeNoteMqDTO;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.LikeAndUnLikeNoteMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Slf4j
@RocketMQMessageListener(topic = MQConstants.TOPIC_COUNT_NOTE_LIKES,
        consumerGroup = "xiaohashu_"+MQConstants.TOPIC_COUNT_NOTE_LIKES)
@Component
public class CountNoteLikeConsumer implements RocketMQListener<String> {

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    private BufferTrigger<String> bufferTrigger = BufferTrigger.<String>batchBlocking()
            .bufferSize(50000).batchSize(1000).linger(Duration.ofSeconds(1))
            .setConsumerEx(this::consumeMessage).build();
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Override
    public void onMessage(String body) {
        bufferTrigger.enqueue(body);
    }

    private void consumeMessage(List<String> bodies)
    {
        log.info("==> 【笔记点赞数】聚合消息, size: {}", bodies.size());
        log.info("==> 【笔记点赞数】聚合消息, {}", JsonUtil.toJsonString(bodies));

        //将bodies转为dto，再统计对应的数据：1000条数据里可能是对不同的笔记的点赞

        List<LikeAndUnLikeNoteMqDTO> list = bodies.stream().map(body->
            JsonUtil.parseObjects(body,LikeAndUnLikeNoteMqDTO.class)
        ).toList();

        Map<Long,List<LikeAndUnLikeNoteMqDTO>> countMap = list.stream()
                .collect(Collectors.groupingBy(LikeAndUnLikeNoteMqDTO::getNoteId));


        List<AggregationCountLikeUnlikeNoteMqDTO> countList = Lists.newArrayList();

        for (Map.Entry<Long, List<LikeAndUnLikeNoteMqDTO>> e : countMap.entrySet()) {
            Long noteId = e.getKey();

            var l = e.getValue();
            Long creatorId = l.get(0).getNoteCreatorId();
            int count = 0;
            for (LikeAndUnLikeNoteMqDTO dto : l) {
                if(Objects.equals(dto.getType(),LikeUnlikeTypeEnum.LIKE.getCode()))
                {
                    count++;
                }else {
                    count--;

                }
            }
            countList.add(AggregationCountLikeUnlikeNoteMqDTO.builder()
                    .noteId(noteId)
                    .creatorId(creatorId)
                    .count(count)
                    .build());
        }
        log.info("## 【笔记点赞数】聚合后的计数数据: {}", JsonUtil.toJsonString(countList));
        //统计完毕，将数据同步至redis

        countList.forEach(item->{
            Long creatorId = item.getCreatorId();
            // 笔记 ID
            Long noteId = item.getNoteId();
            // 聚合后的计数
            Integer count = item.getCount();
            // 笔记维度计数 Redis Key
            String countNoteRedisKey = RedisKeyConstant.buildCountNoteKey(noteId);
            // 判断 Redis 中 Hash 是否存在
            boolean isCountNoteExist = redisTemplate.hasKey(countNoteRedisKey);

            if(isCountNoteExist)
            {
                redisTemplate.opsForHash().increment(countNoteRedisKey,RedisKeyConstant.FIELD_LIKE_TOTAL,count);
            }
            String countUserRedisKey = RedisKeyConstant.buildCountUserKey(creatorId);
            boolean isCountUserExist = redisTemplate.hasKey(countUserRedisKey);
            if(isCountUserExist)
            {
                redisTemplate.opsForHash().increment(countUserRedisKey,RedisKeyConstant.FIELD_LIKE_TOTAL,count);
            }
        });





        //发送MQ
        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(countList)).build();
        String destination = MQConstants.TOPIC_COUNT_LIKES_2_DB;
        rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【计数服务：笔记点赞数入库】MQ 发送成功，SendResult: {}", sendResult);

            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【计数服务：笔记点赞数入库】MQ 发送异常: ", throwable);
            }
        });


    }
}
