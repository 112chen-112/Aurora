package com.quanxiaoha.xiaohashu.comment.biz.service;

import com.quanxiaoha.xiaohashu.comment.biz.model.vo.FindChildCommentItemRspVO;
import com.quanxiaoha.xiaohashu.comment.biz.model.vo.FindCommentItemRspVO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class CommentPageLikes {
    private final NamedParameterJdbcTemplate db;

    public CommentPageLikes(JdbcTemplate jdbc) {
        db = new NamedParameterJdbcTemplate(jdbc);
    }

    // 缓存异步序列化原对象，因此只改返回给当前用户的副本。
    public List<FindCommentItemRspVO> roots(Long viewer, List<FindCommentItemRspVO> rows) {
        var ids = new HashSet<Long>();
        for (var row : rows) {
            ids.add(row.getCommentId());
            if (row.getFirstReplyComment() != null) ids.add(row.getFirstReplyComment().getCommentId());
        }
        var liked = lookup(viewer, ids);
        return rows.stream().map(row -> {
            var first = row.getFirstReplyComment();
            if (first != null) first = first.toBuilder().liked(liked.contains(first.getCommentId())).build();
            return row.toBuilder().liked(liked.contains(row.getCommentId())).firstReplyComment(first).build();
        }).toList();
    }

    public List<FindChildCommentItemRspVO> children(Long viewer, List<FindChildCommentItemRspVO> rows) {
        var liked = lookup(viewer, rows.stream().map(FindChildCommentItemRspVO::getCommentId).toList());
        return rows.stream().map(row -> row.toBuilder().liked(liked.contains(row.getCommentId())).build()).toList();
    }

    private Set<Long> lookup(Long viewer, Collection<Long> ids) {
        if (viewer == null || ids.isEmpty()) return Set.of();
        return new HashSet<>(db.queryForList("""
                SELECT comment_id FROM t_comment_like WHERE user_id=:viewer AND comment_id IN (:ids)
                """, Map.of("viewer", viewer, "ids", ids), Long.class));
    }
}
