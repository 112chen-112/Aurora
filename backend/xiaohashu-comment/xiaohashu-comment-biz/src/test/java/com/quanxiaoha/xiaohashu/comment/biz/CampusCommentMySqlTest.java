package com.quanxiaoha.xiaohashu.comment.biz;

import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.comment.biz.model.vo.FindCommentItemRspVO;
import com.quanxiaoha.xiaohashu.comment.biz.service.CommentDeletionService;
import com.quanxiaoha.xiaohashu.kv.api.KeyValueFeignApi;
import com.quanxiaoha.xiaohashu.kv.dto.req.DeleteCommentContentReqDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CampusCommentMySqlTest {
    @AfterEach
    void clearSession() {
        LoginUserContextHolder.delete();
    }

    @Test
    void bothCommentPreviewFormatsSurviveCacheRoundTrip() {
        var root = FindCommentItemRspVO.builder().commentId(301L)
                .firstReplyComment(FindCommentItemRspVO.builder().commentId(302L).build()).build();
        String json = JsonUtil.toJsonString(root);
        assertTrue(json.contains("\"childComments\":[{"));
        var restored = JsonUtil.parseObjects(json, FindCommentItemRspVO.class);
        assertEquals(302L, restored.getFirstReplyComment().getCommentId());
        assertEquals(1, restored.getChildComments().size());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "AURORA_TEST_PORT", matches = "[0-9]+")
    void branchDeletionOnlyCleansContentAfterCommit() {
        var source = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + System.getenv("AURORA_TEST_PORT") +
                "/xiaohashu?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Shanghai",
                "campus_test", System.getenv("AURORA_TEST_PASSWORD"));
        var db = new JdbcTemplate(source);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var kv = mock(KeyValueFeignApi.class);
        doReturn(Response.success()).when(kv).deleteCommentContent(any());
        var redis = mock(RedisTemplate.class, RETURNS_DEEP_STUBS);
        var service = new CommentDeletionService(db, redis, kv);
        db.update("""
                INSERT INTO t_note(id,title,creator_id,visible,status,is_content_empty)
                VALUES(9001,'删除测试',101,0,1,1)
                """);
        db.update("""
                INSERT INTO t_comment(id,note_id,user_id,level,parent_id,reply_comment_id,
                                      content_uuid,create_time,child_comment_total,first_reply_comment_id)
                VALUES (501,9001,101,1,9001,0,'','2026-12-31 12:00:00',3,502),
                       (502,9001,102,2,501,501,'bbbb0000-0000-4000-8000-000000000502','2026-12-31 13:00:00',0,0),
                       (503,9001,103,2,501,502,'bbbb0000-0000-4000-8000-000000000503','2027-01-02 13:00:00',0,0),
                       (504,9001,102,2,501,501,'','2027-01-03 13:00:00',0,0)
                """);
        db.update("INSERT INTO t_comment_like(user_id,comment_id) VALUES(103,502)");
        LoginUserContextHolder.setUserId(103L);
        assertThrows(BizException.class, () -> tx.execute(s -> service.delete(502L)));
        LoginUserContextHolder.setUserId(102L);
        tx.executeWithoutResult(s -> {
            service.delete(502L);
            s.setRollbackOnly();
        });
        verifyNoInteractions(kv, redis);
        assertEquals(4, db.queryForObject("SELECT COUNT(*) FROM t_comment WHERE note_id=9001", Integer.class));
        var result = tx.execute(s -> service.delete(502L));
        assertEquals(Set.of("502", "503"), Set.copyOf(result.deletedIds()));
        assertEquals(2L, result.commentTotal());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM t_comment_like WHERE comment_id=502", Integer.class));
        assertEquals(504L, db.queryForObject("SELECT first_reply_comment_id FROM t_comment WHERE id=501", Long.class));
        assertEquals(1L, db.queryForObject("SELECT child_comment_total FROM t_comment WHERE id=501", Long.class));
        verify(kv).deleteCommentContent(new DeleteCommentContentReqDTO(9001L, "2026-12", "bbbb0000-0000-4000-8000-000000000502"));
        verify(kv).deleteCommentContent(new DeleteCommentContentReqDTO(9001L, "2027-01", "bbbb0000-0000-4000-8000-000000000503"));
        LoginUserContextHolder.setUserId(101L);
        assertEquals(0L, tx.execute(s -> service.delete(501L)).commentTotal());
        assertEquals(0, db.queryForObject("SELECT comment_total FROM t_note_count WHERE note_id=9001", Integer.class));
        db.update("DELETE FROM t_note_count WHERE note_id=9001");
        db.update("DELETE FROM t_note WHERE id=9001");
    }
}
