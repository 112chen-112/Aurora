package com.quanxiaoha.xiaohashu.count.biz.controller;

import com.quanxiaoha.framework.common.response.Response;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 内部计数接口。按业务 ID 查询，未初始化的汇总记录按 0 返回。 */
@RestController
@RequestMapping("/count")
@RequiredArgsConstructor
public class CountController {
    private final JdbcTemplate db;

    public record NoteKey(Long noteId) {}
    public record UserKey(Long userId) {}
    public record NoteCounts(long noteId, long likeTotal, long collectTotal, long commentTotal) {}
    public record UserCounts(long userId, long fansTotal, long followingTotal, long noteTotal,
                             long likeTotal, long collectTotal) {}

    @PostMapping("/note/data")
    public Response<?> note(@RequestBody NoteKey key) {
        if (key.noteId() == null) return Response.fail("笔记 ID 不能为空");
        var rows = db.query("SELECT like_total,collect_total,comment_total FROM t_note_count WHERE note_id=?",
                (rs, i) -> new NoteCounts(key.noteId(), rs.getLong(1), rs.getLong(2), rs.getLong(3)),
                key.noteId());
        return Response.success(rows.isEmpty() ? new NoteCounts(key.noteId(), 0, 0, 0) : rows.get(0));
    }

    @PostMapping("/user/data")
    public Response<?> user(@RequestBody UserKey key) {
        if (key.userId() == null) return Response.fail("用户 ID 不能为空");
        var rows = db.query("""
                SELECT fans_total,following_total,note_total,like_total,collect_total
                FROM t_user_count WHERE user_id=?
                """, (rs, i) -> new UserCounts(key.userId(), rs.getLong(1), rs.getLong(2), rs.getLong(3),
                rs.getLong(4), rs.getLong(5)), key.userId());
        return Response.success(rows.isEmpty() ? new UserCounts(key.userId(), 0, 0, 0, 0, 0) : rows.get(0));
    }
}
