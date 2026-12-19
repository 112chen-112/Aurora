package com.quanxiaoha.xiaohashu.count.biz.consumer;


import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.constants.RedisKeyConstant;
import com.quanxiaoha.xiaohashu.count.biz.domain.mapper.UserCountDOMapper;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.NoteOperateMqDTO;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.UserIndexRefreshMqDTO;
import com.quanxiaoha.xiaohashu.count.biz.producer.UserIndexRefreshProducer;
import jakarta.annotation.Resource;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
@RocketMQMessageListener(topic = MQConstants.TOPIC_NOTE_OPERATE,
consumerGroup = "xiaohashu_group_" + MQConstants.TOPIC_NOTE_OPERATE)
public class UserNoteCountConsumer implements RocketMQListener<Message> {


    @Resource
    private RedisTemplate<String,Objects> redisTemplate;

    @Resource
    private UserCountDOMapper userCountDOMapper;

    @Resource
    private UserIndexRefreshProducer userIndexRefreshProducer;

    @Override
    public void onMessage(Message message) {
        String body = new String(message.getBody());
        String tag = message.getTags();

        if(Objects.equals(tag,MQConstants.TAG_DELETE_NOTE))
        {
            handleOperateNote(body,-1);
        }else {
            handleOperateNote(body,1);
        }
    }

    private void handleOperateNote(String body,Integer count) {
        NoteOperateMqDTO n = JsonUtil.parseObjects(body, NoteOperateMqDTO.class);
        if(Objects.nonNull(n))
        {
            Long userId = n.getCreatorId();
            String userCountRedisKey = RedisKeyConstant.buildCountUserKey(userId);
            if(redisTemplate.hasKey(userCountRedisKey))
            {
                redisTemplate.opsForHash()
                        .increment(userCountRedisKey,RedisKeyConstant.FIELD_NOTE_TOTAL,count);
            }
            userCountDOMapper.insertOrUpdateNoteCountByUserId(userId,count);
            if (count != null && count != 0) {
                userIndexRefreshProducer.send(java.util.List.of(UserIndexRefreshMqDTO.builder()
                        .userId(userId)
                        .reason("NOTE_TOTAL_CHANGED")
                        .timestamp(System.currentTimeMillis())
                        .build()));
            }

        }
    }


}
