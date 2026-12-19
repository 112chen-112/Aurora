package com.quanxiaoha.xiaohashu.note.biz.consumer;


import com.alibaba.nacos.shaded.com.google.common.util.concurrent.RateLimiter;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.note.biz.constant.MQConstants;
import com.quanxiaoha.xiaohashu.note.biz.domain.dataobject.NoteCollectionDO;
import com.quanxiaoha.xiaohashu.note.biz.domain.mapper.NoteCollectionDOMapper;
import com.quanxiaoha.xiaohashu.note.biz.model.dto.CollectUnCollectNoteMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.annotation.ConsumeMode;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
@Slf4j
@RocketMQMessageListener(consumeMode = ConsumeMode.ORDERLY, topic = MQConstants.TOPIC_COLLECT_OR_UNCOLLECT,
consumerGroup = "xiaohashu_group_" + MQConstants.TOPIC_COLLECT_OR_UNCOLLECT)
public class CollectUnCollect2DBConsumer implements RocketMQListener<Message> {

    @Resource
    private NoteCollectionDOMapper noteCollectionDOMapper;

    RateLimiter rateLimiter = RateLimiter.create(1000);

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    @Override
    public void onMessage(Message message) {

        rateLimiter.acquire();
        String tag = message.getTags();
        String body = new String(message.getBody(), java.nio.charset.StandardCharsets.UTF_8);
        if(Objects.equals(tag,MQConstants.TAG_COLLECT))
        {
            handleCollect(body);
        }else if (Objects.equals(tag,MQConstants.TAG_UnCollect)) {
            handleUnCollect(body);
        }
        log.info("==> CollectUnCollectNoteConsumer 消费了消息 {}, tags: {}", body, tag);

    }

    private void handleUnCollect(String body) {
        CollectUnCollectNoteMqDTO dto = JsonUtil.parseObjects(body,CollectUnCollectNoteMqDTO.class);
        if(Objects.isNull(dto)) return;
        NoteCollectionDO n = NoteCollectionDO
                .builder()
                .createTime(dto.getCreateTime())
                .status(dto.getStatus())
                .noteId(dto.getNoteId())
                .userId(dto.getUserId())
                .build();

        if (noteCollectionDOMapper.update2UnCollectByUserIdAndNoteId(n)>0) sendMQ2CountService(body);

        //发送
    }

    private void handleCollect(String body) {

        CollectUnCollectNoteMqDTO dto = JsonUtil.parseObjects(body,CollectUnCollectNoteMqDTO.class);
        if(Objects.isNull(dto)) return;
        NoteCollectionDO n = NoteCollectionDO
                .builder()
                .createTime(dto.getCreateTime())
                .status(dto.getStatus())
                .noteId(dto.getNoteId())
                .userId(dto.getUserId())
                .build();

        if (noteCollectionDOMapper.selectCountByUserIdAndNoteId(dto.getUserId(),dto.getNoteId())>0) return;
        noteCollectionDOMapper.insertOrUpdate(n);
        //发送MQ给计数服务
        sendMQ2CountService(body);
    }

    private void sendMQ2CountService(String body) {
        String countDestination = MQConstants.TOPIC_COUNT_NOTE_COLLECT;
        org.springframework.messaging.Message<String> message = MessageBuilder.withPayload(body).build();
        rocketMQTemplate.asyncSend(countDestination, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【计数: 笔记收藏】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【计数: 笔记收藏】MQ 发送异常: ", throwable);
            }
        });
    }
}
