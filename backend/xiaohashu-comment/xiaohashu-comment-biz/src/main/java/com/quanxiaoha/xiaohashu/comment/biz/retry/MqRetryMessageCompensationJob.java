package com.quanxiaoha.xiaohashu.comment.biz.retry;

import com.quanxiaoha.xiaohashu.comment.biz.domain.dataobject.MqRetryMessageDO;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.MqRetryMessageDOMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@Slf4j
public class MqRetryMessageCompensationJob {

    @Resource
    private MqRetryMessageDOMapper mqRetryMessageDOMapper;

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    @Resource
    private RetryProperties retryProperties;

    @Scheduled(fixedDelayString = "${retry.compensation-fixed-delay-ms:5000}")
    public void compensate() {
        //扫表获得失败落库的消息
        List<MqRetryMessageDO> pendingMessages = mqRetryMessageDOMapper.selectPendingMessages(
                LocalDateTime.now(), retryProperties.getCompensationScanLimit());
        if (pendingMessages == null || pendingMessages.isEmpty()) {
            return;
        }


        for (MqRetryMessageDO messageDO : pendingMessages) {
            LocalDateTime now = LocalDateTime.now();
            //CAS乐观锁锁住扫到的记录
            int locked = mqRetryMessageDOMapper.markSending(
                    messageDO.getId(),
                    MqRetryMessageStatusEnum.PENDING.getCode(),
                    MqRetryMessageStatusEnum.SENDING.getCode(),
                    now
            );
            //锁不住就下一条
            if (locked == 0) {
                continue;
            }

            //同步发送
            try {
                Message<String> message = MessageBuilder.withPayload(messageDO.getPayload()).build();
                rocketMQTemplate.syncSend(messageDO.getTopic(), message);
                mqRetryMessageDOMapper.markSuccess(
                        messageDO.getId(),
                        MqRetryMessageStatusEnum.SUCCESS.getCode(),
                        LocalDateTime.now()
                );
                log.info("==> MQ补偿发送成功, id={}, topic={}", messageDO.getId(), messageDO.getTopic());
            } catch (Exception e) {
                int retryCount = messageDO.getRetryCount() + 1;
                String lastError = truncateError(e);
                LocalDateTime updateTime = LocalDateTime.now();
                //如果超过了最大重试次数还失败，那就再写回库然后标志位设置为dead
                if (retryCount >= retryProperties.getCompensationMaxAttempts()) {
                    mqRetryMessageDOMapper.markDead(
                            messageDO.getId(),
                            MqRetryMessageStatusEnum.DEAD.getCode(),
                            retryCount,
                            lastError,
                            updateTime
                    );
                    log.error("==> MQ补偿发送达到最大次数, id={}, topic={}, error={}",
                            messageDO.getId(), messageDO.getTopic(), lastError);
                } else {
                    //要不然就解锁后再次写回
                    LocalDateTime nextRetryTime = calculateNextRetryTime(retryCount, updateTime);
                    mqRetryMessageDOMapper.markRetry(
                            messageDO.getId(),
                            MqRetryMessageStatusEnum.PENDING.getCode(),
                            retryCount,
                            nextRetryTime,
                            lastError,
                            updateTime
                    );
                    log.error("==> MQ补偿发送失败, id={}, topic={}, retryCount={}, nextRetryTime={}, error={}",
                            messageDO.getId(), messageDO.getTopic(), retryCount, nextRetryTime, lastError);
                }
            }
        }
    }

    private LocalDateTime calculateNextRetryTime(int retryCount, LocalDateTime baseTime) {
        long interval = Math.round(
                retryProperties.getInitInterval() * Math.pow(retryProperties.getMultiplier(), retryCount)
        );
        return baseTime.plusNanos(interval * 1_000_000L);
    }

    private String truncateError(Exception e) {
        String error = e.getClass().getSimpleName() + ": " + e.getMessage();
        return error.length() > 512 ? error.substring(0, 512) : error;
    }
}
