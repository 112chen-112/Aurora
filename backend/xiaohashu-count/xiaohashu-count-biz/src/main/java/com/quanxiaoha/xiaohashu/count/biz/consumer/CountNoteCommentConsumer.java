package com.quanxiaoha.xiaohashu.count.biz.consumer;


import com.alibaba.nacos.shaded.com.google.common.collect.Lists;
import com.github.phantomthief.collection.BufferTrigger;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.constants.RedisKeyConstant;
import com.quanxiaoha.xiaohashu.count.biz.domain.mapper.NoteCountDOMapper;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.CountPublishCommentMqDTO;
import com.quanxiaoha.xiaohashu.count.biz.producer.NoteIndexRefreshProducer;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

@Component
@Slf4j
@RocketMQMessageListener(consumerGroup = "xiaohashu_group"+ MQConstants.TOPIC_COUNT_NOTE_COMMENT,
topic = MQConstants.TOPIC_COUNT_NOTE_COMMENT)
public class CountNoteCommentConsumer implements RocketMQListener<String> {

    @Resource
    private NoteCountDOMapper noteCountDOMapper;

    BufferTrigger<String> bufferTrigger = BufferTrigger.<String>batchBlocking()
            .bufferSize(50000)
            .setConsumerEx(this::consumeMessage)
            .linger(Duration.ofSeconds(1))
            .batchSize(1000)
            .build();

    @Resource
    RedisTemplate<String,Object> redisTemplate;
    @Resource
    private NoteIndexRefreshProducer noteIndexRefreshProducer;




    @Override
    public void onMessage(String s) {
        bufferTrigger.enqueue(s);
    }
    private void consumeMessage(List<String> bodies)
    {
        log.info("==> 【笔记评论数】聚合消息, size: {}", bodies.size());
        log.info("==> 【笔记评论数】聚合消息, {}", JsonUtil.toJsonString(bodies));

        List<CountPublishCommentMqDTO> countPublishCommentMqDTOList = Lists.newArrayList();
        bodies.forEach(body -> {
            try {
                List<CountPublishCommentMqDTO> list = JsonUtil.parseList(body, CountPublishCommentMqDTO.class);
                countPublishCommentMqDTOList.addAll(list);
            } catch (Exception e) {
                log.error("", e);
            }
        });
        List<Long> noteIds = countPublishCommentMqDTOList.stream()
                .map(CountPublishCommentMqDTO::getNoteId).distinct().toList();
        for (Long noteId : noteIds) {
            noteCountDOMapper.refreshCommentTotal(noteId);
            redisTemplate.opsForHash().delete(RedisKeyConstant.buildCountNoteKey(noteId),
                    RedisKeyConstant.FIELD_COMMENT_TOTAL);
        }
        if (!noteIds.isEmpty()) noteIndexRefreshProducer.send(noteIds, "COMMENT_COUNT_CHANGED");
    }
}
