package com.quanxiaoha.xiaohashu.comment.biz.comsumer;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.RandomUtil;
import com.github.phantomthief.collection.BufferTrigger;
import com.google.common.collect.Lists;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.comment.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.comment.biz.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.comment.biz.service.Impl.CommentServiceImpl;
import com.quanxiaoha.xiaohashu.comment.biz.domain.dataobject.CommentDO;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.CommentDOMapper;
import com.quanxiaoha.xiaohashu.comment.biz.enums.CommentLevelEnum;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.CountPublishCommentMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 和评论的计数服务消费的是同一个topic的消息
 */

@Component
@RocketMQMessageListener(consumerGroup = "xiaohashu_group_first_reply_comment_id" + MQConstants.TOPIC_COUNT_NOTE_COMMENT, // Group 组
        topic = MQConstants.TOPIC_COUNT_NOTE_COMMENT // 主题 Topic
)
@Slf4j
public class OneLevelCommentFirstReplyCommentIdUpdateConsumer implements RocketMQListener<String>{

    @Resource
    private RedisTemplate<String,Object> redisTemplate;
    @Resource
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;

    private BufferTrigger<String> bufferTrigger = BufferTrigger.<String>batchBlocking()
            .bufferSize(50000) // 缓存队列的最大容量
            .batchSize(1000)   // 一批次最多聚合 1000 条
            .linger(Duration.ofSeconds(1)) // 多久聚合一次（1s 一次）
            .setConsumerEx(this::consumeMessage) // 设置消费者方法
            .build();
    @Autowired
    private CommentDOMapper commentDOMapper;


    @Override
    public void onMessage(String body) {
        // 往 bufferTrigger 中添加元素
        bufferTrigger.enqueue(body);
    }

    private void consumeMessage(List<String> bodys) {
        log.info("==> 【一级评论 first_reply_comment_id 更新】聚合消息, size: {}", bodys.size());
        log.info("==> 【一级评论 first_reply_comment_id 更新】聚合消息, {}", JsonUtil.toJsonString(bodys));

        // 将聚合后的消息体 Json 转 List<CountPublishCommentMqDTO>
        List<CountPublishCommentMqDTO> publishCommentMqDTOS = Lists.newArrayList();
        bodys.forEach(body -> {
            try {
                List<CountPublishCommentMqDTO> list = JsonUtil.parseList(body, CountPublishCommentMqDTO.class);
                publishCommentMqDTOS.addAll(list);
            } catch (Exception e) {
                log.error("", e);
            }
        });

        // 过滤出二级评论的 parent_id（即一级评论 ID），并去重，需要更新对应一级评论的 first_reply_comment_id
        List<Long> parentIds = publishCommentMqDTOS.stream()
                .filter(publishCommentMqDTO -> Objects.equals(publishCommentMqDTO.getLevel(), CommentLevelEnum.TWO.getCode()))
                .map(CountPublishCommentMqDTO::getParentId)
                .distinct() // 去重
                .toList();

        if (CollUtil.isEmpty(parentIds)) return;

        // TODO: 先查redis后查数据库，更新第一次获得二级评论的评论的冗余字段

        List<String> redisKeys = parentIds.stream().map(RedisKeyConstants::buildHaveFirstReplyCommentKey).toList();
        List<Object> values = redisTemplate.opsForValue().multiGet(redisKeys);
        // 提取 Redis 中不存在的评论 ID
        List<Long> missingCommentIds = Lists.newArrayList();
        for(int i = 0;i<values.size();i++)
        {
            if(Objects.isNull(values.get(i)))
            {
                missingCommentIds.add(parentIds.get(i));
            }
        }
        if(CollUtil.isEmpty(missingCommentIds)) return;
        
    //不存在则查数据库判断是否需要更新
        List<CommentDO> commentDOS = commentDOMapper.selectByCommentIds(missingCommentIds);
        List<CommentDO> needUpdateCommentDOs = commentDOS.stream().filter(commentDO -> Objects.equals(commentDO.getFirstReplyCommentId(), 0L))
                .toList();

        //同步
        if(CollUtil.isNotEmpty(commentDOS))
        {
            // 已经有冗余数据的批量异步同步到redis中
            threadPoolTaskExecutor.submit(()->{
                List<Long> ids = commentDOS.stream()
                        .filter(commentDO -> !Objects.equals(commentDO.getFirstReplyCommentId(), 0L))
                        .map(CommentDO::getId).toList();
                sync2Redis(ids);
            });

        }

        //落库
        needUpdateCommentDOs.forEach(commentDO -> {
            Long id = commentDO.getId();
            CommentDO earliest = commentDOMapper.selectEarliestByParentId(id);
            if (earliest == null) return; // 消息处理前，回复可能已被删除
            commentDOMapper.updateFirstReplyCommentIdByPrimaryKey(earliest.getId(), id);
            redisTemplate.delete(RedisKeyConstants.buildCommentDetailKey(id));
            CommentServiceImpl.evictLocalComments(List.of(id));
            threadPoolTaskExecutor.submit(() -> sync2Redis(Lists.newArrayList(id)));
        });


    }

    private void sync2Redis(List<Long> ids) {
        List<String> keys = ids.stream().map(RedisKeyConstants::buildHaveFirstReplyCommentKey).toList();

        ValueOperations<String, Object> valueOperations = redisTemplate.opsForValue();

        //管道发送方式，一次性发送多条命令
        redisTemplate.executePipelined((RedisCallback<?>) (connection)->{

            keys.forEach(key->{
                valueOperations.set(key,1, RandomUtil.randomInt(5*60*60), TimeUnit.SECONDS);
            });

            return null;
        });
    }
}
