package com.quanxiaoha.xiaohashu.comment.biz;

import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.CommentDOMapper;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.CommentLikeDOMapper;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.LikeUnlikeCommentMqDTO;
import com.quanxiaoha.xiaohashu.comment.biz.service.CommentLikeBatchWriter;
import com.quanxiaoha.xiaohashu.comment.biz.constants.MQConstants;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import com.quanxiaoha.xiaohashu.comment.biz.model.bo.CommentBO;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.PublishCommentMqDTO;
import com.quanxiaoha.xiaohashu.comment.biz.model.vo.FindCommentItemRspVO;
import com.quanxiaoha.xiaohashu.comment.biz.model.vo.FindChildCommentItemRspVO;
import com.quanxiaoha.xiaohashu.comment.biz.rpc.KeyValueRpcService;
import com.quanxiaoha.xiaohashu.comment.biz.service.CommentBatchWriter;
import com.quanxiaoha.xiaohashu.comment.biz.service.CommentPageLikes;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "AURORA_TEST_PORT", matches = "[0-9]+")
class CampusCommentWriteMySqlTest {
    private JdbcTemplate db;
    private TransactionTemplate tx;
    private CommentBatchWriter writer;
    private CommentLikeDOMapper likes;
    private KeyValueRpcService kv;

    @BeforeEach
    void setup() throws Exception {
        var url = "jdbc:mysql://127.0.0.1:" + System.getenv("AURORA_TEST_PORT") +
                "/xiaohashu?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Shanghai";
        var ds = new DriverManagerDataSource(url, "campus_test", System.getenv("AURORA_TEST_PASSWORD"));
        db = new JdbcTemplate(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(ds);
        factory.setMapperLocations(new PathMatchingResourcePatternResolver().getResources("classpath:mapper/Comment*DOMapper.xml"));
        var sessions = new SqlSessionTemplate(Objects.requireNonNull(factory.getObject()));
        likes = sessions.getMapper(CommentLikeDOMapper.class);
        kv = mock(KeyValueRpcService.class);
        when(kv.batchSaveCommentContent(anyList())).thenReturn(true);
        writer = new CommentBatchWriter(sessions.getMapper(CommentDOMapper.class), kv, tx);
    }

    @Test
    void recountFollowsCommittedLikesAndRetriesFailedNotification() {
        var mq = mock(RocketMQTemplate.class);
        var service = new CommentLikeBatchWriter(likes, tx, mq);
        var event = new LikeUnlikeCommentMqDTO(103L, 301L, 1, LocalDateTime.now());
        var ok = new SendResult();
        ok.setSendStatus(SendStatus.SEND_OK);
        var seen = new ArrayList<Integer>();
        when(mq.syncSend(eq(MQConstants.TOPIC_COUNT_COMMENT_LIKE_2_DB), anyString())).thenAnswer(invocation -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            assertEquals("[{\"commentId\":301}]", invocation.getArgument(1, String.class));
            seen.add(likes.selectCountByUserIdAndCommentId(103L, 301L));
            return seen.size() == 1 ? null : ok;
        });
        assertEquals(0, likes.selectCountByUserIdAndCommentId(103L, 301L));
        try {
            assertThrows(IllegalStateException.class, () -> service.write(List.of(event)));
            service.write(List.of(event));
            event.setType(0);
            service.write(List.of(event));
            assertEquals(List.of(1, 1, 0), seen);
        } finally {
            db.update("DELETE FROM t_comment_like WHERE user_id=103 AND comment_id=301");
        }
    }

    @Test
    void likedIsPerViewerForRootPreviewAndExpandedReplies() {
        tx.executeWithoutResult(s -> {
            db.update("INSERT INTO t_comment_like(user_id,comment_id) VALUES(103,301),(103,302)");
            var likes = new CommentPageLikes(db);
            var root = FindCommentItemRspVO.builder().commentId(301L)
                    .firstReplyComment(FindCommentItemRspVO.builder().commentId(302L).build()).build();
            var page = List.of(root);
            var child = List.of(FindChildCommentItemRspVO.builder().commentId(302L).build());
            var mine = likes.roots(103L, page).get(0);
            assertTrue(mine.isLiked());
            assertTrue(mine.getFirstReplyComment().isLiked());
            assertTrue(likes.children(103L, child).get(0).isLiked());
            assertFalse(root.isLiked());
            assertFalse(root.getFirstReplyComment().isLiked());
            assertFalse(likes.roots(null, page).get(0).isLiked());
            assertFalse(likes.children(101L, child).get(0).isLiked());
            db.update("DELETE FROM t_comment_like WHERE user_id=103 AND comment_id=301");
            assertFalse(likes.roots(103L, page).get(0).isLiked());
            s.setRollbackOnly();
        });
    }

    private PublishCommentMqDTO event(long id, long replyId) {
        var message = PublishCommentMqDTO.builder().noteId(201L).commentId(id).replyCommentId(replyId)
                .content("跨月回复").creatorId(103L).contentUuid(UUID.randomUUID().toString())
                .createTime(LocalDateTime.of(2026,12,31,23,59,59,999999999)).build();
        return JsonUtil.parseObjects(JsonUtil.toJsonString(message), PublishCommentMqDTO.class);
    }

    @Test
    void replayAndMixedBatchOnlyForwardNewRows() {
        tx.executeWithoutResult(s -> {
            var first = event(8001, 302);
            var added = writer.write(List.of(first, first));
            assertEquals(1, added.size());
            assertEquals(301L, added.get(0).getParentId());
            assertEquals(302L, added.get(0).getReplyCommentId());
            assertEquals(first.getContentUuid(), added.get(0).getContentUuid());
            assertEquals("2026-12", db.queryForObject("SELECT DATE_FORMAT(create_time,'%Y-%m') FROM t_comment WHERE id=8001",String.class));
            assertTrue(writer.write(List.of(first)).isEmpty());
            var next = writer.write(List.of(first, event(8002, 0)));
            assertEquals(List.of(8002L), next.stream().map(CommentBO::getId).toList());
            verify(kv, times(2)).batchSaveCommentContent(argThat(rows -> rows.size() == 1));
            s.setRollbackOnly();
        });
    }

    @Test
    void removedOrMismatchedReplyIsNotPromoted() {
        tx.executeWithoutResult(s -> {
            var removed = event(8003, 302);
            db.update("DELETE FROM t_comment WHERE id=302");
            var wrongNote = event(8004, 301);
            wrongNote.setNoteId(202L);
            assertTrue(writer.write(List.of(removed, wrongNote)).isEmpty());
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM t_comment WHERE id IN (8003,8004)",Integer.class));
            verifyNoInteractions(kv);
            s.setRollbackOnly();
        });
    }

    @Test
    void failedKvRollsBackAndRetryUsesSameLegacyKey() {
        var msg = event(8005, 301);
        msg.setContentUuid(null);
        var keys = new ArrayList<String>();
        when(kv.batchSaveCommentContent(anyList())).thenAnswer(call -> {
            List<CommentBO> rows = call.getArgument(0);
            keys.add(rows.get(0).getContentUuid());
            return keys.size() > 1;
        });
        assertThrows(IllegalStateException.class, () -> writer.write(List.of(msg)));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM t_comment WHERE id=8005",Integer.class));
        tx.executeWithoutResult(s -> {
            assertEquals(1, writer.write(List.of(msg)).size());
            assertEquals(keys.get(0), keys.get(1));
            s.setRollbackOnly();
        });
    }
}
