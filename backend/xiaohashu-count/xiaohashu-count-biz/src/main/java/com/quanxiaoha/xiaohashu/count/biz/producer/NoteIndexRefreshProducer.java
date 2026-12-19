package com.quanxiaoha.xiaohashu.count.biz.producer;

import cn.hutool.core.collection.CollUtil;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.NoteIndexRefreshMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Component
@Slf4j
public class NoteIndexRefreshProducer {

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    public void send(Collection<Long> noteIds, String reason) {
        if (CollUtil.isEmpty(noteIds)) {
            return;
        }

        long now = System.currentTimeMillis();
        List<NoteIndexRefreshMqDTO> payload = noteIds.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .map(noteId -> NoteIndexRefreshMqDTO.builder()
                        .noteId(noteId)
                        .reason(reason)
                        .timestamp(now)
                        .build())
                .collect(Collectors.toList());

        if (CollUtil.isEmpty(payload)) {
            return;
        }

        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(payload)).build();
        rocketMQTemplate.asyncSend(MQConstants.TOPIC_NOTE_INDEX_REFRESH, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【计数服务：笔记索引刷新】MQ 发送成功，noteIds: {}, sendResult: {}",
                        payload.stream().map(NoteIndexRefreshMqDTO::getNoteId).toList(), sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【计数服务：笔记索引刷新】MQ 发送异常", throwable);
            }
        });
    }
}
