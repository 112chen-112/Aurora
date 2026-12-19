package com.quanxiaoha.xiaohashu.count.biz.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NoteCountRefresh {
    private final JdbcTemplate db;

    /**
     * 同一作者的发布、删除、点赞和收藏都按作者、笔记顺序加锁。
     * 用明细重算，同一批消息因失败而重试时不会重复累加。
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void refresh(long noteId) {
        Long author = db.queryForObject("SELECT creator_id FROM t_note WHERE id=?", Long.class, noteId);
        db.update("""
                INSERT INTO t_user_count(user_id) VALUES (?)
                ON DUPLICATE KEY UPDATE user_id=VALUES(user_id)
                """, author);
        db.update("""
                INSERT INTO t_note_count(note_id,like_total,collect_total)
                VALUES (?,
                    (SELECT COUNT(*) FROM t_note_like WHERE note_id=? AND status=1),
                    (SELECT COUNT(*) FROM t_note_collection WHERE note_id=? AND status=1))
                ON DUPLICATE KEY UPDATE like_total=VALUES(like_total), collect_total=VALUES(collect_total)
                """, noteId, noteId, noteId);
        // 先按笔记汇总，再统计作者的有效笔记，避免点赞和收藏明细互相乘倍。
        var totals = db.queryForMap("""
                SELECT COUNT(*) AS notes, COALESCE(SUM(c.like_total),0) AS likes,
                       COALESCE(SUM(c.collect_total),0) AS collections
                FROM t_note n LEFT JOIN t_note_count c ON c.note_id=n.id
                WHERE n.creator_id=? AND n.status=1
                """, author);
        db.update("""
                UPDATE t_user_count SET note_total=?,like_total=?,collect_total=? WHERE user_id=?
                """, totals.get("notes"), totals.get("likes"), totals.get("collections"), author);
    }
}
