package com.quanxiaoha.xiaohashu.note.biz.consumer;


import com.alibaba.nacos.shaded.com.google.common.util.concurrent.RateLimiter;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.note.biz.constant.MQConstants;
import com.quanxiaoha.xiaohashu.note.biz.domain.dataobject.NoteLikeDO;
import com.quanxiaoha.xiaohashu.note.biz.domain.mapper.NoteLikeDOMapper;
import com.quanxiaoha.xiaohashu.note.biz.enums.LikeUnlikeTypeEnum;
import com.quanxiaoha.xiaohashu.note.biz.model.dto.LikeAndUnLikeNoteMqDTO;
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
@RocketMQMessageListener(consumeMode = ConsumeMode.ORDERLY, topic = MQConstants.TOPIC_LIKE_OR_UNLIKE,
        consumerGroup = "xiaohashu_group_"+ MQConstants.TOPIC_LIKE_OR_UNLIKE)
public class LikeUnlike2DBConsumer implements RocketMQListener<Message> {


    RateLimiter rateLimiter = RateLimiter.create(1000);

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    @Resource
    private NoteLikeDOMapper noteLikeDOMapper;

    @Override
    public void onMessage(Message message) {
        rateLimiter.acquire();
        String body = new String(message.getBody(), java.nio.charset.StandardCharsets.UTF_8);
        String tags = message.getTags();
        log.info("==> LikeUnlikeNoteConsumer 消费了消息 {}, tags: {}", body, tags);
        if(Objects.equals(tags, MQConstants.TAG_LIKE))
        {
            handleLikeMsg(body);
        }else if(Objects.equals(tags,MQConstants.TAG_UNLIKE))
        {
            handleUnlikeMsg(body);
        }else {
            return;
        }

    }

    private void handleUnlikeMsg(String body) {
        LikeAndUnLikeNoteMqDTO dto = JsonUtil.parseObjects(body,LikeAndUnLikeNoteMqDTO.class);
        if (Objects.isNull(dto)) return;
        NoteLikeDO noteLikeDO = NoteLikeDO.builder()
                .noteId(dto.getNoteId()).userId(dto.getUserId())
                .createTime(dto.getCreateTime())
                .status(LikeUnlikeTypeEnum.UNLIKE.getCode()).build();
        if (noteLikeDOMapper.unlikeUpdate(noteLikeDO)==0) return;
        // 更新数据库成功后，发送计数 MQ
        org.springframework.messaging.Message<String> message = MessageBuilder.withPayload(body)
                .build();

        // 异步发送 MQ 消息
        rocketMQTemplate.asyncSend(MQConstants.TOPIC_COUNT_NOTE_LIKE, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【计数: 取消点赞】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【计数: 取消点赞】MQ 发送异常: ", throwable);
            }
        });

    }

    private void handleLikeMsg(String body) {

        LikeAndUnLikeNoteMqDTO dto = JsonUtil.parseObjects(body,LikeAndUnLikeNoteMqDTO.class);
        if (Objects.isNull(dto)) return;
        NoteLikeDO noteLikeDO = NoteLikeDO.builder()
                .noteId(dto.getNoteId()).userId(dto.getUserId())
                .createTime(dto.getCreateTime())
                .status(LikeUnlikeTypeEnum.LIKE.getCode()).build();
        if (noteLikeDOMapper.selectCountUserLikeNote(dto.getUserId(),dto.getNoteId())>0) return;
        noteLikeDOMapper.insertOrUpdate(noteLikeDO);
        org.springframework.messaging.Message<String> message = MessageBuilder.withPayload(body)
                .build();

        // 异步发送 MQ 消息
        rocketMQTemplate.asyncSend(MQConstants.TOPIC_COUNT_NOTE_LIKE, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【计数: 笔记点赞】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【计数: 笔记点赞】MQ 发送异常: ", throwable);
            }
        });

    }
}
