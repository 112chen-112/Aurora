package com.quanxiaoha.xiaohashu.count.biz.consumer;

import cn.hutool.core.collection.CollUtil;
import com.alibaba.nacos.shaded.com.google.common.collect.Lists;
import com.github.phantomthief.collection.BufferTrigger;
import com.google.common.base.Objects;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.constants.RedisKeyConstant;
import com.quanxiaoha.xiaohashu.count.biz.domain.mapper.CommentDOMapper;
import com.quanxiaoha.xiaohashu.count.biz.enums.CommentLevelEnum;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.CountPublishCommentMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Component
@RocketMQMessageListener(topic = MQConstants.TOPIC_COUNT_NOTE_COMMENT,consumerGroup =
        "xiaohashu_group_child_comment_total" + MQConstants.TOPIC_COUNT_NOTE_COMMENT)
public class CountChildCommentConsumer implements RocketMQListener<String> {

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    @Resource
    private CommentDOMapper commentDOMapper;

     private BufferTrigger<String> bufferTrigger = BufferTrigger.<String>batchBlocking()
             .setConsumerEx(this::consumeMessage)
             .batchSize(1000)
             .linger(Duration.ofSeconds(1))
             .bufferSize(50000)
             .build();
    @Autowired
    private RedisTemplate<Object, Object> redisTemplate;


    @Override
    public void onMessage(String body) {
        bufferTrigger.enqueue(body);
    }

    private void consumeMessage(List<String> bodies)
    {
        log.info("==> 【笔记二级评论数】聚合消息, size: {}", bodies.size());
        log.info("==> 【笔记二级评论数】聚合消息, {}", JsonUtil.toJsonString(bodies));
        List<CountPublishCommentMqDTO> countPublishCommentMqDTOList = Lists.newArrayList();
        bodies.forEach(body->{
            try{
                List<CountPublishCommentMqDTO> list = JsonUtil.parseList(body, CountPublishCommentMqDTO.class);
                countPublishCommentMqDTOList.addAll(list);

            }catch (Exception e)
            {
                log.error("Json转换失败",e);
            }
        });
        //过滤出Map,键是parentId，值是属其下的二级评论
        Map<Long, List<CountPublishCommentMqDTO>> map = countPublishCommentMqDTOList.stream()
                .filter(dto -> Objects.equal(dto.getLevel(), CommentLevelEnum.TWO.getCode()))
                .collect(Collectors.groupingBy(CountPublishCommentMqDTO::getParentId));

        if (CollUtil.isEmpty(map)) return;

        //更新数据库和缓存中对应评论的子评论的计数
        map.forEach((parentId,dtos)->
        {

            //TODO 更新缓存中评论计数数据？

            String k = RedisKeyConstant.buildCountCommentKey(parentId);
            if(redisTemplate.hasKey(k))
            {
                redisTemplate.opsForHash().increment(k,
                        RedisKeyConstant.FIELD_CHILD_COMMENT_TOTAL,
                        CollUtil.size(dtos));
            }
            commentDOMapper.updateChildCommentTotal(parentId,CollUtil.size(dtos));
        });

        //子评论计数完成后，发送一条MQ去更新热度值
        //这里的Id全都是一级评论，刚好用来更新heat
        Set<Long> commentIds = map.keySet();
        // 异步发送计数 MQ, 更新评论热度值
        org.springframework.messaging.Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(commentIds))
                .build();

        // 异步发送 MQ 消息

        rocketMQTemplate.asyncSend(MQConstants.TOPIC_COMMENT_HEAT_UPDATE, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【评论热度值更新】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【评论热度值更新】MQ 发送异常: ", throwable);
            }
        });

    }
}
