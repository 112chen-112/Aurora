package com.quanxiaoha.xiaohashu.comment.biz.service;

import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.quanxiaoha.framework.common.constants.DateConstants;
import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.xiaohashu.comment.biz.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.comment.biz.enums.ResponseCodeEnum;
import com.quanxiaoha.xiaohashu.comment.biz.service.Impl.CommentServiceImpl;
import com.quanxiaoha.xiaohashu.kv.api.KeyValueFeignApi;
import com.quanxiaoha.xiaohashu.kv.dto.req.DeleteCommentContentReqDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class CommentDeletionService {
    private final JdbcTemplate db;
    private final RedisTemplate<String, Object> redis;
    private final KeyValueFeignApi kv;

    private record Entry(long id, long replyTo, String contentId, String month) {}
    public record Result(List<String> deletedIds, long commentTotal) {}

    @Transactional(rollbackFor = Exception.class)
    public Result delete(Long commentId) {
        Long viewer = LoginUserContextHolder.getUserId();
        if (viewer == null) throw new BizException(ResponseCodeEnum.COMMENT_CANT_OPERATE);
        // 先锁定笔记，串行处理同一讨论中的删除。只允许作者发起删除。
        var rows = db.queryForList("""
                SELECT c.note_id,c.user_id,IF(c.level=1,c.id,c.parent_id) AS root_id
                FROM t_note n JOIN t_comment c ON n.id=c.note_id
                WHERE c.id=? AND n.status=1 AND (n.visible=0 OR n.creator_id=?) FOR UPDATE
                """, commentId, viewer);
        if (rows.isEmpty()) throw new BizException(ResponseCodeEnum.COMMENT_NOT_FOUND);
        var row = rows.get(0);
        if (((Number) row.get("user_id")).longValue() != viewer.longValue()) {
            throw new BizException(ResponseCodeEnum.COMMENT_CANT_OPERATE);
        }
        long noteId = ((Number) row.get("note_id")).longValue();
        long rootId = ((Number) row.get("root_id")).longValue();
        var thread = db.query("""
                SELECT id,reply_comment_id,content_uuid,create_time FROM t_comment
                WHERE note_id=? AND (id=? OR (level=2 AND parent_id=?))
                ORDER BY create_time,id FOR UPDATE
                """, (rs, i) -> new Entry(rs.getLong("id"), rs.getLong("reply_comment_id"),
                rs.getString("content_uuid"), rs.getTimestamp("create_time").toLocalDateTime()
                .format(DateConstants.DATE_FORMAT_Y_M)), noteId, rootId, rootId);

        // 一级评论删除整串回复。删除某条二级回复时，按 reply_comment_id 保留其他分支。
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(commentId);
        if (rootId == commentId) {
            thread.forEach(item -> ids.add(item.id()));
        } else {
            Map<Long, List<Long>> children = new HashMap<>();
            for (var item : thread) {
                children.computeIfAbsent(item.replyTo(), k -> new ArrayList<>()).add(item.id());
            }
            var pending = new ArrayDeque<>(ids);
            while (!pending.isEmpty()) {
                for (long id : children.getOrDefault(pending.remove(), List.of())) {
                    if (ids.add(id)) pending.add(id);
                }
            }
        }

        var named = new NamedParameterJdbcTemplate(db);
        named.update("DELETE FROM t_comment_like WHERE comment_id IN (:ids)", Map.of("ids", ids));
        int removed = named.update("DELETE FROM t_comment WHERE note_id=:noteId AND id IN (:ids)",
                Map.of("ids", ids, "noteId", noteId));
        if (removed != ids.size()) throw new BizException(ResponseCodeEnum.COMMENT_NOT_FOUND);
        if (!ids.contains(rootId)) {
            var remaining = thread.stream().filter(item -> item.id() != rootId && !ids.contains(item.id())).toList();
            long first = remaining.isEmpty() ? 0 : remaining.get(0).id();
            db.update("""
                    UPDATE t_comment SET child_comment_total=?,first_reply_comment_id=?,
                    reply_total=?,heat=ROUND(like_total * 0.7 + ? * 0.3, 2) WHERE id=? AND note_id=?
                    """, remaining.size(), first, remaining.stream().filter(e -> e.replyTo() == rootId).count(),
                    remaining.size(), rootId, noteId);
        }
        long total = db.queryForObject("SELECT COUNT(*) FROM t_comment WHERE note_id=?", Long.class, noteId);
        db.update("""
                INSERT INTO t_note_count(note_id,comment_total) VALUES(?,?)
                ON DUPLICATE KEY UPDATE comment_total=?
                """, noteId, total, total);

        var deleted = thread.stream().filter(item -> ids.contains(item.id())).toList();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                clearCaches(noteId, rootId, ids);
                for (var entry : deleted) {
                    if (entry.contentId() == null || entry.contentId().isBlank()) continue;
                    try {
                        var response = kv.deleteCommentContent(
                                new DeleteCommentContentReqDTO(noteId, entry.month(), entry.contentId()));
                        if (response == null || !response.isSuccess()) log.warn("评论正文待清理 {}", entry.id());
                    } catch (Exception ex) {
                        log.warn("评论正文清理失败 {}", entry.id(), ex);
                    }
                }
            }
        });
        return new Result(ids.stream().map(String::valueOf).toList(), total);
    }

    private void clearCaches(long noteId, long rootId, Set<Long> removed) {
        Set<Long> affected = new HashSet<>(removed);
        affected.add(rootId);
        CommentServiceImpl.evictLocalComments(affected);
        Set<String> keys = new HashSet<>();
        keys.add(RedisKeyConstants.buildCommentListKey(noteId));
        keys.add(RedisKeyConstants.buildChildCommentListKey(rootId));
        keys.add(RedisKeyConstants.buildHaveFirstReplyCommentKey(rootId));
        for (long id : affected) {
            keys.add(RedisKeyConstants.buildCommentDetailKey(id));
            keys.add(RedisKeyConstants.buildCountCommentKey(id));
        }
        try {
            redis.delete(keys);
            redis.opsForHash().delete(RedisKeyConstants.buildNoteCommentTotalKey(noteId),
                    RedisKeyConstants.FIELD_COMMENT_TOTAL);
        } catch (Exception ex) {
            log.warn("评论已删除，缓存待清理 {}", rootId, ex);
        }
    }
}
