package com.quanxiaoha.xiaohashu.comment.biz.service;

import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.comment.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.CommentLikeDOMapper;
import com.quanxiaoha.xiaohashu.comment.biz.enums.LikeUnlikeCommentTypeEnum;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.LikeUnlikeCommentMqDTO;
import lombok.RequiredArgsConstructor;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;

/** 顺序消费同一评论的操作。先提交明细，再通知计数服务按明细重算。 */
@Service
@RequiredArgsConstructor
public class CommentLikeBatchWriter {
    private final CommentLikeDOMapper likes;
    private final TransactionTemplate tx;
    private final RocketMQTemplate mq;

    public void write(List<LikeUnlikeCommentMqDTO> batch) {
        if (batch.isEmpty()) return;
        var added = batch.stream().filter(op -> LikeUnlikeCommentTypeEnum.LIKE.getCode().equals(op.getType())).toList();
        var removed = batch.stream().filter(op -> LikeUnlikeCommentTypeEnum.UNLIKE.getCode().equals(op.getType())).toList();
        if (added.size() + removed.size() != batch.size()) throw new IllegalArgumentException("未知评论点赞操作");

        tx.executeWithoutResult(status -> {
            if (!removed.isEmpty()) likes.batchDelete(removed);
            if (!added.isEmpty()) likes.batchInsert(added);
        });

        // 发送失败交回原顺序队列重试。即使重放没有改变行数，也必须再次发送。
        var ids = batch.stream().map(LikeUnlikeCommentMqDTO::getCommentId).distinct()
                .map(id -> Map.of("commentId", id)).toList();
        var result = mq.syncSend(MQConstants.TOPIC_COUNT_COMMENT_LIKE_2_DB, JsonUtil.toJsonString(ids));
        if (result == null || result.getSendStatus() != SendStatus.SEND_OK) {
            throw new IllegalStateException("评论点赞计数通知未确认");
        }
    }
}
