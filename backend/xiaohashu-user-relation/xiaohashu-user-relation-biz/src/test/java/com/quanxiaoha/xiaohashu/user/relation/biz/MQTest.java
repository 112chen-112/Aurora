package com.quanxiaoha.xiaohashu.user.relation.biz;

import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.user.relation.biz.contants.MQConstants;
import com.quanxiaoha.xiaohashu.user.relation.biz.domain.dataobject.FollowingDO;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.dto.CountFollowUnfollowMqDTO;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.dto.FollowUserMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.time.LocalDateTime;

@Slf4j
@SpringBootTest
public class MQTest {

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    public void testMQ()
    {
        for(long i = 100000L;i<101000L;i++)
        {
            FollowUserMqDTO f = FollowUserMqDTO
                    .builder()
                    .userId(i)
                    .followUserId(i)
                    .createTime(LocalDateTime.now())
                    .build();
            Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(f)).build();
            String destination = MQConstants.TOPIC_FOLLOW_OR_UNFOLLOW+":"+MQConstants.TAG_FOLLOW;
            rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
                @Override
                public void onSuccess(SendResult sendResult) {
                    log.info("mq push!");
                }

                @Override
                public void onException(Throwable throwable) {
                    log.info("damn! mq push failed!");
                }
            });

        }
    }

    @Test
    void testSendCountFollowUnfollowMQ(){
        String destination = MQConstants.TOPIC_COUNT_FOLLOWING;
        for(int i = 0;i<3200;i++)
        {
            CountFollowUnfollowMqDTO c = CountFollowUnfollowMqDTO
                    .builder()
                    .targetUserId(2L)
                    .userId((long) i).build();
            Message<String> message = MessageBuilder
                    .withPayload(JsonUtil.toJsonString(c)).build();
            rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
                @Override
                public void onSuccess(SendResult sendResult) {
                    log.info("==> 【计数服务：粉丝数】MQ 发送成功，SendResult: {}", sendResult);
                }

                @Override
                public void onException(Throwable throwable) {
                    log.error("==> 【计数服务：粉丝数】MQ 发送异常: ", throwable);
                }
            });
        }
    }
}
