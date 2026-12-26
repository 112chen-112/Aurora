package com.quanxiaoha.xiaohashu.comment.biz.service;

import com.quanxiaoha.xiaohashu.comment.biz.domain.dataobject.CommentDO;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.CommentDOMapper;
import com.quanxiaoha.xiaohashu.comment.biz.enums.CommentLevelEnum;
import com.quanxiaoha.xiaohashu.comment.biz.model.bo.CommentBO;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.PublishCommentMqDTO;
import com.quanxiaoha.xiaohashu.comment.biz.rpc.KeyValueRpcService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class CommentBatchWriter {
    private final CommentDOMapper mapper;
    private final KeyValueRpcService kv;
    private final TransactionTemplate tx;

    public List<CommentBO> write(List<PublishCommentMqDTO> batch) {
        if (batch.isEmpty()) return List.of();
        var unique = new LinkedHashMap<Long, PublishCommentMqDTO>();
        var ids = new TreeSet<Long>();
        for (var event : batch) {
            if (unique.putIfAbsent(event.getCommentId(), event) != null) continue;
            ids.add(event.getCommentId());
            if (isReply(event)) ids.add(event.getReplyCommentId());
        }
        return tx.execute(status -> {
            // 锁定去重和目标检查所需的行。并发插入冲突由整个事务回滚重试。
            var stored = new HashMap<Long, CommentDO>();
            for (var row : mapper.lockByIds(List.copyOf(ids))) stored.put(row.getId(), row);

            var fresh = new ArrayList<CommentBO>();
            for (var event : unique.values()) {
                if (stored.containsKey(event.getCommentId())) continue;
                CommentDO target = null;
                if (isReply(event)) {
                    target = stored.get(event.getReplyCommentId());
                    if (target == null || !event.getNoteId().equals(target.getNoteId())) {
                        log.warn("跳过失效回复，评论编号 {}，目标 {}", event.getCommentId(), event.getReplyCommentId());
                        continue;
                    }
                }
                fresh.add(build(event, target));
            }
            if (fresh.isEmpty()) return List.<CommentBO>of();
            if (mapper.batchInsert(fresh) != fresh.size()) throw new IllegalStateException("评论插入行数不符");
            var texts = fresh.stream().filter(row -> !row.getIsContentEmpty()).toList();
            if (!texts.isEmpty() && !kv.batchSaveCommentContent(texts)) {
                throw new IllegalStateException("评论正文写入失败");
            }
            return fresh;
        });
    }

    private static boolean isReply(PublishCommentMqDTO event) {
        return event.getReplyCommentId() != null && event.getReplyCommentId() != 0L;
    }

    private static CommentBO build(PublishCommentMqDTO event, CommentDO target) {
        boolean reply = target != null;
        long rootId = event.getNoteId();
        if (reply) {
            rootId = Objects.equals(target.getLevel(), CommentLevelEnum.TWO.getCode())
                    ? target.getParentId() : target.getId();
        }
        // 与 MySQL DATETIME 的秒精度对齐。跨月重试也使用原发布时刻与同一正文键。
        var created = event.getCreateTime().withNano(0);
        boolean empty = StringUtils.isBlank(event.getContent());
        // 兼容升级前不带 UUID 的待消费消息，沿用稳定的业务编号组合。
        String uuid = empty ? "" : event.getContentUuid();
        if (!empty && StringUtils.isBlank(uuid)) uuid = new UUID(event.getNoteId(), event.getCommentId()).toString();
        return CommentBO.builder()
                .id(event.getCommentId()).userId(event.getCreatorId()).noteId(event.getNoteId())
                .replyCommentId(reply ? target.getId() : 0L).replyUserId(reply ? target.getUserId() : 0L)
                .level((reply ? CommentLevelEnum.TWO : CommentLevelEnum.ONE).getCode()).parentId(rootId)
                .likeTotal(0L).replyTotal(0L).isTop(false).createTime(created).updateTime(created)
                .imageUrl(StringUtils.defaultIfBlank(event.getImageUrl(), "")).isContentEmpty(empty)
                .contentUuid(uuid).content(event.getContent()).build();
    }
}
