package com.quanxiaoha.xiaohashu.comment.biz.retry;

import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.comment.biz.domain.dataobject.MqRetryMessageDO;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.MqRetryMessageDOMapper;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.PublishCommentMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.retry.RetryCallback;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Component
@Slf4j
public class SendMqRetryHelper {

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    @Resource
    private RetryTemplate retryTemplate;

    @Resource(name = "taskExecutor")
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;

    @Resource
    private MqRetryMessageDOMapper mqRetryMessageDOMapper;

    public void asyncSend(String topic, String body) {
        log.info("==> 开始异步发送MQ, topic={}, body={}", topic, body);
        Message<String> message = MessageBuilder.withPayload(body).build();

        try {
            rocketMQTemplate.asyncSend(topic, message, new SendCallback() {
                @Override
                public void onSuccess(SendResult sendResult) {
                    log.info("==> [评论发布] MQ发送成功, sendResult={}", sendResult);
                }

                @Override
                public void onException(Throwable throwable) {
                    log.error("==> [评论发布] MQ异步发送异常, topic={}", topic, throwable);
                    handleRetry(topic, message);
                }
            });
        } catch (Exception e) {
            log.error("==> [评论发布] MQ异步发送直接抛异常, topic={}", topic, e);
            handleRetry(topic, message);
        }
    }

    private void handleRetry(String topic, Message<String> message) {
        threadPoolTaskExecutor.submit(() -> {
            try {
                retryTemplate.execute((RetryCallback<Void, RuntimeException>) context -> {
                    log.info("==> 开始重试MQ发送, retryCount={}, topic={}, time={}",
                            context.getRetryCount(), topic, LocalDateTime.now());
                    rocketMQTemplate.syncSend(topic, message);
                    return null;
                });
            } catch (Exception e) {
                fallback(e, topic, message.getPayload());
            }
        });
    }

    private void fallback(Exception e, String topic, String payload) {
        persistRetryMessage(e, topic, payload);
    }

    @Retryable(
            retryFor = {Exception.class},
            maxAttempts = 3,
            backoff = @Backoff(delay = 1000, multiplier = 2)
    )
    public void send(String topic, PublishCommentMqDTO publishCommentMqDTO) {
        log.info("==> 开始同步发送MQ, topic={}, payload={}", topic, publishCommentMqDTO);
        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(publishCommentMqDTO)).build();
        rocketMQTemplate.syncSend(topic, message);
    }

    @Recover
    public void asyncSendMessageFallback(Exception e, String topic, PublishCommentMqDTO publishCommentMqDTO) {
        log.error("==> MQ多次发送失败, 进入兜底落库, topic={}, payload={}", topic, publishCommentMqDTO, e);
        persistRetryMessage(e, topic, JsonUtil.toJsonString(publishCommentMqDTO));
    }

    private void persistRetryMessage(Exception e, String topic, String payload) {
        LocalDateTime now = LocalDateTime.now();
        String messageKey = buildMessageKey(topic, payload);
        MqRetryMessageDO messageDO = MqRetryMessageDO.builder()
                .bizType(topic)
                .topic(topic)
                .messageKey(messageKey)
                .payload(payload)
                .status(MqRetryMessageStatusEnum.PENDING.getCode())
                .retryCount(0)
                .nextRetryTime(now)
                .lastError(truncateError(e))
                .createTime(now)
                .updateTime(now)
                .build();

        int inserted = mqRetryMessageDOMapper.insertIgnore(messageDO);
        if (inserted > 0) {
            log.error("==> MQ发送失败消息已落库, topic={}, messageKey={}", topic, messageKey, e);
        } else {
            log.error("==> MQ发送失败消息落库被忽略(可能重复), topic={}, messageKey={}", topic, messageKey, e);
        }
    }

    private String buildMessageKey(String topic, String payload) {
        return DigestUtils.md5DigestAsHex((topic + ":" + payload).getBytes(StandardCharsets.UTF_8));
    }

    private String truncateError(Exception e) {
        String error = e.getClass().getSimpleName() + ": " + e.getMessage();
        return error.length() > 512 ? error.substring(0, 512) : error;
    }
}
