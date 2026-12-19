package com.quanxiaoha.xiaohashu.count.biz.consumer;


import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.constants.RedisKeyConstant;
import com.quanxiaoha.xiaohashu.count.biz.service.NoteCountRefresh;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.NoteOperateMqDTO;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.UserIndexRefreshMqDTO;
import com.quanxiaoha.xiaohashu.count.biz.producer.UserIndexRefreshProducer;
import jakarta.annotation.Resource;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;


@Component
@RocketMQMessageListener(topic = MQConstants.TOPIC_NOTE_OPERATE,
consumerGroup = "xiaohashu_group_" + MQConstants.TOPIC_NOTE_OPERATE)
public class UserNoteCountConsumer implements RocketMQListener<Message> {


    @Resource
    private RedisTemplate<String, Object> redisTemplate;

    @Resource
    private NoteCountRefresh totals;

    @Resource
    private UserIndexRefreshProducer userIndexRefreshProducer;

    @Override
    public void onMessage(Message message) {
        String body = new String(message.getBody(), java.nio.charset.StandardCharsets.UTF_8);
        NoteOperateMqDTO n = JsonUtil.parseObjects(body, NoteOperateMqDTO.class);
        if (n == null) return;
        totals.refresh(n.getNoteId());
        Long userId = n.getCreatorId();
        redisTemplate.delete(RedisKeyConstant.buildCountUserKey(userId));
        userIndexRefreshProducer.send(java.util.List.of(UserIndexRefreshMqDTO.builder()
                .userId(userId)
                .reason("NOTE_TOTAL_CHANGED")
                .timestamp(System.currentTimeMillis())
                .build()));
    }
}
