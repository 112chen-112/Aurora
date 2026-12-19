package com.quanxiaoha.xiaohashu.count.biz;

import com.quanxiaoha.xiaohashu.count.biz.controller.CountController;
import com.quanxiaoha.xiaohashu.count.biz.controller.CountController.*;
import com.quanxiaoha.xiaohashu.count.biz.domain.mapper.CommentDOMapper;
import com.quanxiaoha.xiaohashu.count.biz.domain.mapper.NoteCountDOMapper;
import org.apache.ibatis.session.SqlSession;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import com.quanxiaoha.xiaohashu.count.biz.service.NoteCountRefresh;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfEnvironmentVariable(named = "AURORA_TEST_PORT", matches = "[0-9]+")
class CampusCountMySqlTest {
    private DriverManagerDataSource source() {
        return new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + System.getenv("AURORA_TEST_PORT") +
                "/xiaohashu?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Shanghai",
                "campus_test", System.getenv("AURORA_TEST_PASSWORD"));
    }

    @Test
    void summariesUseBusinessKeysAndDefaultToZero() {
        var controller = new CountController(new JdbcTemplate(source()));
        assertEquals(new NoteCounts(201, 2, 2, 2), controller.note(new NoteKey(201L)).getData());
        assertEquals(new UserCounts(101, 2, 0, 2, 2, 2), controller.user(new UserKey(101L)).getData());
        assertEquals(new NoteCounts(9999, 0, 0, 0), controller.note(new NoteKey(9999L)).getData());
    }

    @Test
    void replayAndDelayedRefreshUseOnlySurvivingDetails() throws Exception {
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source());
        factory.setTransactionFactory(new org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory());
        factory.setMapperLocations(new PathMatchingResourcePatternResolver().getResources("classpath:mapper/*DOMapper.xml"));
        try (SqlSession session = factory.getObject().openSession(false);
             var stmt = session.getConnection().createStatement()) {
            var comments = session.getMapper(CommentDOMapper.class);
            var notes = session.getMapper(NoteCountDOMapper.class);
            stmt.executeUpdate("INSERT INTO t_comment_like(user_id,comment_id) VALUES(101,301)");
            try {
                for (int repeat = 0; repeat < 2; repeat++) {
                    comments.refreshChildCommentTotal(301L);
                    comments.refreshLikeTotal(301L);
                    notes.refreshCommentTotal(201L);
                }
                try (var rs = stmt.executeQuery("""
                        SELECT c.like_total,c.child_comment_total,c.reply_total,n.comment_total
                        FROM t_comment c JOIN t_note_count n ON c.note_id=n.note_id WHERE c.id=301
                        """)) {
                    rs.next();
                    assertEquals(1, rs.getInt(1));
                    assertEquals(1, rs.getInt(2));
                    assertEquals(1, rs.getInt(3));
                    assertEquals(2, rs.getInt(4));
                }
                stmt.executeUpdate("DELETE FROM t_comment_like WHERE comment_id=301");
                stmt.executeUpdate("DELETE FROM t_comment WHERE id=302");
                comments.refreshChildCommentTotal(301L);
                comments.refreshLikeTotal(301L);
                notes.refreshCommentTotal(201L);
                try (var rs = stmt.executeQuery("""
                        SELECT c.like_total,c.child_comment_total,n.comment_total
                        FROM t_comment c JOIN t_note_count n ON c.note_id=n.note_id WHERE c.id=301
                        """)) {
                    rs.next();
                    assertEquals(0, rs.getInt(1));
                    assertEquals(0, rs.getInt(2));
                    assertEquals(1, rs.getInt(3));
                }
            } finally {
                session.rollback(true);
            }
        }
    }

    @Test
    void concurrentRefreshesPreserveOtherCounters() throws Exception {
        var source = source();
        var db = new JdbcTemplate(source);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        var service = new NoteCountRefresh(db);
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try {
            var jobs = java.util.stream.IntStream.range(0, 2).mapToObj(worker -> pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                for (int i = 0; i < 3; i++) tx.executeWithoutResult(s -> service.refresh(201L));
                return true;
            })).toList();
            for (var job : jobs) job.get(25, TimeUnit.SECONDS);
            var controller = new CountController(db);
            assertEquals(new NoteCounts(201, 2, 2, 2), controller.note(new NoteKey(201L)).getData());
            assertEquals(new UserCounts(101, 2, 0, 2, 2, 2), controller.user(new UserKey(101L)).getData());
        } finally {
            pool.shutdownNow();
        }
    }
}
