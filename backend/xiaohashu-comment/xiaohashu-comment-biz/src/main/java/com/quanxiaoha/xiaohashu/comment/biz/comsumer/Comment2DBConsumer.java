package com.quanxiaoha.xiaohashu.comment.biz.comsumer;

import cn.hutool.core.collection.CollUtil;
import com.alibaba.nacos.shaded.com.google.common.util.concurrent.RateLimiter;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.comment.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.comment.biz.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.comment.biz.domain.dataobject.CommentDO;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.CommentDOMapper;
import com.quanxiaoha.xiaohashu.comment.biz.enums.CommentLevelEnum;
import com.quanxiaoha.xiaohashu.comment.biz.model.bo.CommentBO;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.CountPublishCommentMqDTO;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.PublishCommentMqDTO;
import com.quanxiaoha.xiaohashu.comment.biz.rpc.KeyValueRpcService;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.exception.MQClientException;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.protocol.heartbeat.MessageModel;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@Slf4j
/**
 * 评论落库消费者。
 *
 * <p>核心职责：
 * <p>1. 订阅评论发布主题，批量消费评论发布消息；
 * <p>2. 根据 replyCommentId 判断评论层级，并补齐父子关系、被回复用户等信息；
 * <p>3. 将评论元数据批量落到 MySQL，将评论正文批量写入 KV 服务；
 * <p>4. 将一层评论同步到 Redis ZSet，作为热评排序的候选集合；
 * <p>5. 发送评论计数 MQ，驱动下游更新评论数、回复数等统计信息。
 *
 * <p>设计特点：
 * <p>- 发布评论接口只负责投递 MQ，真正的持久化在消费者侧异步执行，以降低主链路 RT；
 * <p>- 批量消费 + 批量查询 + 批量插入，减少数据库交互次数；
 * <p>- 评论正文与评论元数据分离存储，数据库只保存 contentUuid 等元信息；
 * <p>- 评论树深度固定为两层：若回复目标本身是二层评论，当前评论仍挂载到其所属的一层父评论下。
 *
 * <p>事务边界：
 * <p>- MySQL 元数据写入与 KV 正文写入在同一个事务模板中执行，任一失败则整体回滚；
 * <p>- Redis 热评同步和计数消息发送在事务成功后执行，避免缓存与主数据不一致。
 */
public class Comment2DBConsumer {

    @Value("${rocketmq.name-server}")
    private String nameSrvAddr;

    private DefaultMQPushConsumer consumer;

    private final RateLimiter rateLimiter = RateLimiter.create(1000);

    @Resource
    private KeyValueRpcService keyValueRpcService;

    @Resource
    private TransactionTemplate transactionTemplate;

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    @Resource
    private RedisTemplate<String, Object> redisTemplate;

    /**
     * 初始化 RocketMQ PushConsumer，并注册批量消息监听器。
     *
     * <p>处理流程：
     * <p>1. 从评论发布主题批量拉取消息；
     * <p>2. 通过限流器限制消费速率，避免瞬时流量压垮 DB 和下游 RPC；
     * <p>3. 批量查询被回复评论，补齐层级、父评论、被回复用户等信息；
     * <p>4. 在事务内完成评论元数据落库和评论正文写入；
     * <p>5. 事务成功后同步 Redis 热评集合，并发送评论计数 MQ。
     *
     * <p>消费成功返回 {@code CONSUME_SUCCESS}，失败返回 {@code RECONSUME_LATER}，
     * 由 RocketMQ 负责后续重试。
     */
    @Bean
    public DefaultMQPushConsumer mqPushConsumer(CommentDOMapper commentDOMapper) throws MQClientException {
        String group = "xiaohashu_group_" + MQConstants.TOPIC_PUBLISH_COMMENT;

        consumer = new DefaultMQPushConsumer(group);
        consumer.setNamesrvAddr(nameSrvAddr);
        consumer.subscribe(MQConstants.TOPIC_PUBLISH_COMMENT, "*");
        consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_LAST_OFFSET);
        consumer.setMessageModel(MessageModel.CLUSTERING);
        consumer.setConsumeMessageBatchMaxSize(30);

        // 批量消费评论消息；在真正访问 DB / RPC 之前先限流，保护下游依赖。
        consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
            try {
                rateLimiter.acquire();

                List<PublishCommentMqDTO> publishCommentMqDTOS = Lists.newArrayList();
                msgs.forEach(msg -> {
                    String msgJson = new String(msg.getBody());
                    log.info("==> Consumer - Received message: {}", msgJson);
                    publishCommentMqDTOS.add(JsonUtil.parseObjects(msgJson, PublishCommentMqDTO.class));
                });

                // 先汇总本批次所有 replyCommentId，再一次性查询，避免逐条查库。
                List<Long> replyCommentIds = publishCommentMqDTOS.stream()
                        .filter(Objects::nonNull)
                        .map(PublishCommentMqDTO::getReplyCommentId)
                        .filter(Objects::nonNull)
                        .toList();

                List<CommentDO> replyCommentDOs = null;
                //提取回复的评论的Id
                if (CollUtil.isNotEmpty(replyCommentIds)) {
                    replyCommentDOs = commentDOMapper.selectByCommentIds(replyCommentIds);
                }

                Map<Long, CommentDO> commentIdAndCommentDOMap = Maps.newHashMap();
                if (CollUtil.isNotEmpty(replyCommentDOs)) {
                    commentIdAndCommentDOMap = replyCommentDOs.stream()
                            .collect(Collectors.toMap(CommentDO::getId, commentDO -> commentDO));
                }

                // 默认先按一层评论构造，后续若存在 replyCommentId 再修正为二层评论。
                List<CommentBO> commentBOS = Lists.newArrayList();
                for (PublishCommentMqDTO publishCommentMqDTO : publishCommentMqDTOS) {
                    CommentBO commentBO = CommentBO.builder()
                            .userId(publishCommentMqDTO.getCreatorId())
                            .id(publishCommentMqDTO.getCommentId())
                            .noteId(publishCommentMqDTO.getNoteId())
                            .replyCommentId(0L)
                            .isTop(false)
                            .level(CommentLevelEnum.ONE.getCode())
                            .createTime(LocalDateTime.now())
                            .replyUserId(0L)
                            .replyTotal(0L)
                            .parentId(publishCommentMqDTO.getNoteId())
                            .updateTime(LocalDateTime.now())
                            .isContentEmpty(true)
                            .likeTotal(0L)
                            .imageUrl(StringUtils.isBlank(publishCommentMqDTO.getImageUrl()) ? "" : publishCommentMqDTO.getImageUrl())
                            .build();

                    String content = publishCommentMqDTO.getContent();
                    if (StringUtils.isNotBlank(content)) {
                        // 评论正文单独存储到 KV，数据库中只保留 contentUuid 等元信息。
                        commentBO.setContentUuid(UUID.randomUUID().toString());
                        commentBO.setIsContentEmpty(false);
                        commentBO.setContent(content);
                    }

                    Long replyCommentId = publishCommentMqDTO.getReplyCommentId();
                    if (Objects.nonNull(replyCommentId)) {
                        // 当前评论属于回复评论，需要补齐被回复评论、父评论和被回复用户。
                        CommentDO replyCommentDO = commentIdAndCommentDOMap.get(replyCommentId);
                        if (Objects.nonNull(replyCommentDO)) {
                            commentBO.setReplyCommentId(replyCommentId);
                            commentBO.setLevel(CommentLevelEnum.TWO.getCode());
                            commentBO.setReplyUserId(replyCommentDO.getUserId());
                            commentBO.setParentId(replyCommentDO.getId());

                            // 若回复目标本身是二层评论，当前评论仍然挂到它所属的一层父评论下，
                            // 从而保证评论树最大深度固定为 2 层。
                            if (Objects.equals(replyCommentDO.getLevel(), CommentLevelEnum.TWO.getCode())) {
                                commentBO.setParentId(replyCommentDO.getParentId());
                            }
                        }
                    }

                    commentBOS.add(commentBO);
                }

                log.info("## Cleaned CommentBOS: {}", JsonUtil.toJsonString(commentBOS));

                // 评论元数据落库与正文写入 KV 需要保持一致，因此放在同一个事务里执行。
                Integer insertRows = transactionTemplate.execute(status -> {
                    try {
                        int count = commentDOMapper.batchInsert(commentBOS);

                        List<CommentBO> contentComments = commentBOS.stream()
                                .filter(commentBO -> Boolean.FALSE.equals(commentBO.getIsContentEmpty()))
                                .toList();
                        if (CollUtil.isNotEmpty(contentComments)) {
                            keyValueRpcService.batchSaveCommentContent(contentComments);
                        }

                        return count;
                    } catch (Exception e) {
                        status.setRollbackOnly();
                        log.error("", e);
                        throw e;
                    }
                });

                // 主数据写入成功后，才继续同步缓存并发送计数消息。
                if (Objects.nonNull(insertRows) && insertRows > 0) {
                    List<CountPublishCommentMqDTO> dtos = commentBOS.stream()
                            .map(commentBO -> CountPublishCommentMqDTO.builder()
                                    .level(commentBO.getLevel())
                                    .noteId(commentBO.getNoteId())
                                    .parentId(commentBO.getParentId())
                                    .commentId(commentBO.getId())
                                    .build())
                            .toList();

                    org.springframework.messaging.Message<String> message =
                            MessageBuilder.withPayload(JsonUtil.toJsonString(dtos)).build();

                    // 只有一层评论进入笔记级热评集合，二层评论不参与该维度排序。
                    syncOneLevelComment2RedisZSet(commentBOS);

                    rocketMQTemplate.asyncSend(MQConstants.TOPIC_COUNT_NOTE_COMMENT, message, new SendCallback() {
                        @Override
                        public void onSuccess(SendResult sendResult) {
                            log.info("==> [Count: Publish Comment] MQ send success, SendResult: {}", sendResult);
                        }

                        @Override
                        public void onException(Throwable throwable) {
                            log.error("==> [Count: Publish Comment] MQ send exception", throwable);
                        }
                    });
                }

                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            } catch (Exception e) {
                log.error("", e);
                return ConsumeConcurrentlyStatus.RECONSUME_LATER;
            }
        });

        consumer.start();
        return consumer;
    }

    /**
     * 将一层评论同步到 Redis ZSet。
     *
     * <p>用途：
     * <p>- 每篇笔记维护一个独立的评论热度集合；
     * <p>- 新发布的一层评论先以初始热度 0 进入集合；
     * <p>- 后续再通过点赞、回复等行为异步更新热度分值。
     *
     * <p>实现上先按 noteId 分组，再通过 Lua 脚本批量写入，
     * 以减少网络往返并保证批量更新过程的原子性。
     */
    private void syncOneLevelComment2RedisZSet(List<CommentBO> commentBOS) {
        // 按 noteId 聚合一层评论；每篇笔记维护一个独立的评论有序集合。
        Map<Long, List<CommentBO>> commentIdAndBOListMap = commentBOS.stream()
                .filter(commentBO -> Objects.equals(commentBO.getLevel(), CommentLevelEnum.ONE.getCode()))
                .collect(Collectors.groupingBy(CommentBO::getNoteId));

        commentIdAndBOListMap.forEach((noteId, commentBOList) -> {
            String key = RedisKeyConstants.buildCommentListKey(noteId);

            DefaultRedisScript<Long> script = new DefaultRedisScript<>();
            script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/add_hot_comments.lua")));
            script.setResultType(Long.class);

            // Lua 参数格式：[commentId1, score1, commentId2, score2, ...]
            List<Object> args = Lists.newArrayList();
            commentBOList.forEach(commentBO -> {
                args.add(commentBO.getId());
                args.add(0);
            });

            // 初始热度统一为 0，后续由点赞、回复等事件驱动热度更新。
            redisTemplate.execute(script, Collections.singletonList(key), args.toArray());
        });
    }

    /**
     * 容器关闭时优雅关闭 MQ Consumer，避免连接泄漏和重复消费风险。
     */
    @PreDestroy
    public void destroy() {
        if (Objects.nonNull(consumer)) {
            try {
                consumer.shutdown();
            } catch (Exception e) {
                log.error("", e);
            }
        }
    }
}
