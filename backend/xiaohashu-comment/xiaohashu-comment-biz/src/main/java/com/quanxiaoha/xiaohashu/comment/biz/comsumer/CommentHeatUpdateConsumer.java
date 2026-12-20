package com.quanxiaoha.xiaohashu.comment.biz.comsumer;

import com.alibaba.nacos.shaded.com.google.common.collect.Sets;
import com.github.phantomthief.collection.BufferTrigger;
import com.google.common.collect.Lists;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.comment.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.comment.biz.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.comment.biz.domain.dataobject.CommentDO;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.CommentDOMapper;
import com.quanxiaoha.xiaohashu.comment.biz.model.bo.CommentHeatBO;
import com.quanxiaoha.xiaohashu.comment.biz.util.HeatCalculator;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * @author: 犬小哈
 * @date: 2024/8/9 11:52
 * @version: v1.0.0
 * @description: 评论热度值计算
 **/
@Component
@RocketMQMessageListener(consumerGroup = "xiaohashu_group_" + MQConstants.TOPIC_COMMENT_HEAT_UPDATE, // Group 组
        topic = MQConstants.TOPIC_COMMENT_HEAT_UPDATE // 主题 Topic
)
@Slf4j
public class CommentHeatUpdateConsumer implements RocketMQListener<String> {

    @Resource
    private RedisTemplate<String,Object> redisTemplate;

    @Resource
    private CommentDOMapper commentDOMapper;

    private BufferTrigger<String> bufferTrigger = BufferTrigger.<String>batchBlocking()
            .bufferSize(50000) // 缓存队列的最大容量
            .batchSize(300)   // 一批次最多聚合 300 条
            .linger(Duration.ofSeconds(2)) // 多久聚合一次（2s 一次）
            .setConsumerEx(this::consumeMessage) // 设置消费者方法
            .build();

    @Override
    public void onMessage(String body) {
        // 往 bufferTrigger 中添加元素
        bufferTrigger.enqueue(body);
    }

    private void consumeMessage(List<String> bodys) {
        log.info("==> 【评论热度值计算】聚合消息, size: {}", bodys.size());
        log.info("==> 【评论热度值计算】聚合消息, {}", JsonUtil.toJsonString(bodys));

        // 将聚合后的消息体 Json 转 Set<Long>, 去重相同的评论 ID, 防止重复计算
        Set<Long> commentIds = Sets.newHashSet();
        bodys.forEach(body -> {
            try {
                Set<Long> list = JsonUtil.parseSet(body, Long.class);
                commentIds.addAll(list);
            } catch (Exception e) {
                log.error("", e);
            }
        });
        log.info("==> 去重后的评论 ID: {}", commentIds);
        if (commentIds.isEmpty()) return;
        List<Long> commentIdsList = commentIds.stream().toList();
        List<CommentDO> commentDOS = commentDOMapper.selectByCommentIds(commentIdsList);

        List<CommentHeatBO> commentHeatBOS = Lists.newArrayList();
        List<Long> ids = Lists.newArrayList();

        commentDOS.forEach(commentDO -> {
            if (commentDO.getLevel() != 1) return; // 热榜只展示一级评论
            Long commentId = commentDO.getId();
            Long likeTotal = commentDO.getLikeTotal();
            Long childCount = commentDO.getChildCommentTotal();

            BigDecimal heat = HeatCalculator.calculateHeat(likeTotal, childCount);

            ids.add(commentId);
            commentHeatBOS.add(CommentHeatBO.builder()
                    .id(commentId)
                    .heat(heat.doubleValue())
                    .noteId(commentDO.getNoteId()).build());
        });
        if (ids.isEmpty()) return;
        int count = commentDOMapper.batchUpdateHeatByCommentIds(ids,commentHeatBOS);
        if(count == 0) return;
        updateRedisHotComments(commentHeatBOS);

    }

    private void updateRedisHotComments(List<CommentHeatBO> commentHeatBOS) {
        Map<Long, List<CommentHeatBO>> noteIdAndBOListMap = commentHeatBOS.stream()
                .collect(Collectors.groupingBy(CommentHeatBO::getNoteId));

        noteIdAndBOListMap.forEach((noteId,bos)->{
            String key = RedisKeyConstants.buildCommentListKey(noteId);
            DefaultRedisScript<Long> script = new DefaultRedisScript<>();
            // Lua 脚本路径
            script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/update_hot_comments.lua")));
            // 返回值类型
            script.setResultType(Long.class);
            List<Object> args = Lists.newArrayList();
            bos.forEach(commentHeatBO -> {
                args.add(commentHeatBO.getId()); // Member: 评论ID
                args.add(commentHeatBO.getHeat()); // Score: 热度值
            });

            // 执行 Lua 脚本
            redisTemplate.execute(script, Collections.singletonList(key), args.toArray());

        });

    }
}
