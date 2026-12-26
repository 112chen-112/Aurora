package com.quanxiaoha.xiaohashu.note.biz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.xiaohashu.note.biz.controller.NoteBrowseController;
import com.quanxiaoha.xiaohashu.note.biz.controller.NoteBrowseController.*;
import com.quanxiaoha.xiaohashu.note.biz.domain.dataobject.NoteCollectionDO;
import com.quanxiaoha.xiaohashu.note.biz.domain.dataobject.NoteLikeDO;
import com.quanxiaoha.xiaohashu.note.biz.domain.mapper.*;
import com.quanxiaoha.xiaohashu.note.biz.model.vo.*;
import com.quanxiaoha.xiaohashu.note.biz.rpc.*;
import com.quanxiaoha.xiaohashu.note.biz.service.NoteCatalog;
import com.quanxiaoha.xiaohashu.note.biz.service.impl.NoteServiceImpl;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByIdRespDTO;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 由 tests/mysql_check.py 在一次性 MySQL 实例执行。只替代外部 RPC、Redis 和 MQ。 */
@EnabledIfEnvironmentVariable(named = "AURORA_TEST_PORT", matches = "[0-9]+")
class CampusMySqlTest {
    private JdbcTemplate db;
    private TransactionTemplate tx;
    private SqlSessionTemplate sessions;
    private NoteCatalog catalog;
    private NoteBrowseController browse;
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setup() throws Exception {
        String url = "jdbc:mysql://127.0.0.1:" + System.getenv("AURORA_TEST_PORT") +
                "/xiaohashu?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Shanghai";
        var source = new DriverManagerDataSource(url, "campus_test", System.getenv("AURORA_TEST_PASSWORD"));
        db = new JdbcTemplate(source);
        tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new PathMatchingResourcePatternResolver().getResources("classpath:mapper/*DOMapper.xml"));
        sessions = new SqlSessionTemplate(Objects.requireNonNull(factory.getObject()));
        catalog = new NoteCatalog(db);
        browse = new NoteBrowseController(db, catalog);
    }

    @AfterEach
    void cleanup() {
        LoginUserContextHolder.delete();
    }

    @Test
    void browseAndPrivacy() {
        assertEquals(3, browse.discover(new Discover(0L, 1)).getTotalCount());
        assertEquals(2, browse.discover(new Discover(1L, 1)).getTotalCount());
        assertTrue(browse.discover(new Discover(1L, 2)).getData().isEmpty());
        assertEquals(3, ((List<?>) browse.channels().getData()).size());
        assertEquals(1, ((List<?>) browse.topics(new TopicFilter("学习")).getData()).size());
        assertEquals(0, browse.profile(new Profile(103L, 1, 1)).getTotalCount());
        assertThrows(BizException.class, () -> catalog.requireReadable(204L, null));
        LoginUserContextHolder.setUserId(103L);
        assertEquals(1, browse.profile(new Profile(103L, 1, 1)).getTotalCount());
        assertEquals(1, browse.profile(new Profile(103L, 2, 1)).getTotalCount());
        assertEquals(1, browse.profile(new Profile(103L, 3, 1)).getTotalCount());
        assertEquals(Boolean.TRUE, ((Map<?, ?>) browse.interaction(new NoteKey(201L)).getData()).get("isLiked"));
        assertEquals(Boolean.FALSE, ((Map<?, ?>) browse.interaction(new NoteKey(202L)).getData()).get("isLiked"));
        catalog.requireReadable(204L, 103L);
        assertThrows(BizException.class, () -> catalog.lockForEdit(201L, 103L));
        assertThrows(DataIntegrityViolationException.class, () ->
                db.update("INSERT INTO t_note_like(user_id,note_id,status) VALUES(101,999999,1)"));
    }

    @Test
    void topicContractAndReport() throws Exception {
        var legacy = json.readValue("""
                {"channelId":1,"topics":[11,"新话题","新话题"]}
                """, PublishNoteReqVO.class);
        tx.executeWithoutResult(status -> {
            var topics = catalog.resolveForPublish(legacy);
            assertEquals(2, topics.size());
            assertEquals(topics, catalog.resolve(1L, List.of(11L), List.of("新话题"), null));
            assertThrows(BizException.class, () -> catalog.resolve(999L, List.of(11L), null, null));
            assertThrows(BizException.class, () -> catalog.resolve(1L, List.of(999L), null, null));
            var summary = json.valueToTree(browse.overview().getData());
            assertEquals(3, summary.at("/totals/notes").asInt());
            assertEquals(2, summary.at("/totals/likes").asInt());
            assertEquals(3, summary.at("/totals/collections").asInt());
            assertEquals(2, summary.at("/totals/comments").asInt());
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM t_comment WHERE note_id=201 AND level=1", Integer.class));
            assertEquals(2, summary.at("/topics/1/total").asInt());
            assertEquals(0, summary.at("/topics/2/total").asInt());
            assertEquals(0, summary.at("/pending").size());
            db.update("UPDATE t_note_count SET like_total=99 WHERE note_id=201");
            assertEquals("待核对", json.valueToTree(browse.overview().getData()).at("/pending/0/result").asText());
            status.setRollbackOnly();
        });
    }

    @Test
    void mixedTopicsKeepFirstOccurrenceAndSnapshot() throws Exception {
        var input = json.readValue("""
                {"channelId":1,"topics":["期末",12,"自习",12," 期末 ","学习交流"]}
                """, PublishNoteReqVO.class);
        tx.executeWithoutResult(s -> {
            var topics = catalog.resolveForPublish(input);
            assertEquals(List.of("期末", "学习交流", "自习"), topics.stream().map(NoteCatalog.Topic::name).toList());
            catalog.bind(201L, 1L, topics);
            assertEquals(topics, catalog.topics(201L));
            input.setTopicIds(List.of(11L));
            assertThrows(BizException.class, () -> catalog.resolveForPublish(input));
            s.setRollbackOnly();
        });
    }

    @Test
    void missingAndUnavailableBodyAreDistinct() {
        var client = mock(com.quanxiaoha.xiaohashu.kv.api.KeyValueFeignApi.class);
        var kv = new KeyValueRpcService();
        ReflectionTestUtils.setField(kv, "keyValueFeignApi", client);
        doReturn(com.quanxiaoha.framework.common.response.Response.fail("KV-20000", "不存在"))
                .doReturn(com.quanxiaoha.framework.common.response.Response.fail("KV-10000", "服务异常"))
                .when(client).findNoteById(any());
        String key = UUID.randomUUID().toString();
        assertEquals("NOTE-20012", assertThrows(BizException.class, () -> kv.findNoteContent(key)).getErrorCode());
        assertEquals("NOTE-20013", assertThrows(BizException.class, () -> kv.findNoteContent(key)).getErrorCode());
    }

    @Test
    void cancelAndReactivate() {
        tx.executeWithoutResult(status -> {
            var likes = sessions.getMapper(NoteLikeDOMapper.class);
            var collections = sessions.getMapper(NoteCollectionDOMapper.class);
            var like = NoteLikeDO.builder().noteId(201L).userId(102L).createTime(LocalDateTime.now()).status(0).build();
            assertEquals(1, likes.unlikeUpdate(like));
            assertEquals(0, likes.unlikeUpdate(like));
            assertEquals(0, likes.selectCountUserLikeNote(102L, 201L));
            like.setStatus(1);
            likes.insertOrUpdate(like);
            assertEquals(1, likes.selectCountUserLikeNote(102L, 201L));
            var saved = NoteCollectionDO.builder().noteId(201L).userId(102L).createTime(LocalDateTime.now()).status(0).build();
            assertEquals(1, collections.update2UnCollectByUserIdAndNoteId(saved));
            assertEquals(0, collections.selectNoteIsCollected(102L, 201L));
            saved.setStatus(1);
            collections.insertOrUpdate(saved);
            assertEquals(1, collections.selectNoteIsCollected(102L, 201L));
            assertEquals(List.of(201L), collections.selectNoteIdsByUserId(102L));
            status.setRollbackOnly();
        });
    }

    @Test
    void noteLifecycleAndRollback() {
        long id = 92345678901234567L;
        LoginUserContextHolder.setUserId(101L);
        var notes = sessions.getMapper(NoteDOMapper.class);
        var service = new NoteServiceImpl();
        var ids = mock(DistributedIdGeneratorRpcService.class);
        when(ids.getSnowflakeId()).thenReturn(String.valueOf(id));
        var kv = mock(KeyValueRpcService.class);
        var versions = new HashMap<String, String>();
        when(kv.saveNoteContent(anyString(), anyString())).thenAnswer(invocation -> {
            versions.put(invocation.getArgument(0), invocation.getArgument(1));
            return true;
        });
        when(kv.findNoteContent(anyString())).thenAnswer(invocation -> versions.get(invocation.getArgument(0)));
        when(kv.deleteNoteContent(anyString())).thenAnswer(invocation -> versions.remove(invocation.getArgument(0)) != null);
        var users = mock(UserRPCService.class);
        when(users.findUserById(101L)).thenReturn(FindUserByIdRespDTO.builder().id(101L).nickName("星野").build());
        var executor = new ThreadPoolTaskExecutor();
        executor.initialize();
        ReflectionTestUtils.setField(service, "idGeneratorRpcService", ids);
        ReflectionTestUtils.setField(service, "noteDOMapper", notes);
        ReflectionTestUtils.setField(service, "catalog", catalog);
        ReflectionTestUtils.setField(service, "keyValueRpcService", kv);
        ReflectionTestUtils.setField(service, "userRPCService", users);
        ReflectionTestUtils.setField(service, "taskExecutor", executor);
        ReflectionTestUtils.setField(service, "rocketMQTemplate", mock(RocketMQTemplate.class));
        ReflectionTestUtils.setField(service, "redisTemplate", mock(RedisTemplate.class, RETURNS_DEEP_STUBS));
        try {
            var create = PublishNoteReqVO.builder().title("新笔记").type(0).imgUris(List.of("/campus/201.svg"))
                    .channelId(2L).topics(List.of(json.getNodeFactory().textNode("期末"),
                            json.getNodeFactory().numberNode(12))).build();
            tx.executeWithoutResult(s -> assertTrue(service.publishNote(create).isSuccess()));
            assertEquals(2, catalog.topics(id).size());
            assertEquals("期末", notes.selectByPrimaryKey(id).getTopicName());
            assertEquals(catalog.topics(id).get(0).id(), notes.selectByPrimaryKey(id).getTopicId());
            assertEquals(2L, notes.selectByPrimaryKey(id).getChannelId());
            assertTrue(notes.selectByPrimaryKey(id).getIsContentEmpty());
            var update = UpdateNoteReqVO.builder().id(id).title("已修改").content("首版正文")
                    .type(0).imgUris(create.getImgUris()).build();
            tx.executeWithoutResult(s -> service.updateNote(update));
            var detail = service.findNoteDetailById(new FindNoteDetailReqVO(id)).getData();
            assertEquals("已修改", detail.getTitle());
            assertEquals("首版正文", detail.getContent());
            assertEquals(2, detail.getTopics().size());
            String uuid = notes.selectByPrimaryKey(id).getContentUuid();
            update.setContent("待回滚正文");
            tx.executeWithoutResult(s -> {
                service.updateNote(update);
                s.setRollbackOnly();
            });
            assertEquals(uuid, notes.selectByPrimaryKey(id).getContentUuid());
            assertEquals(Map.of(uuid, "首版正文"), versions);
            update.setContent("");
            tx.executeWithoutResult(s -> service.updateNote(update));
            assertTrue(versions.isEmpty());
            assertTrue(notes.selectByPrimaryKey(id).getIsContentEmpty());
            tx.executeWithoutResult(s -> service.deleteNote(new DeleteNoteReqVO(id)));
            assertNull(notes.selectByPrimaryKey(id));
            assertThrows(BizException.class, () -> catalog.requireReadable(id, 101L));
            assertEquals(2, catalog.topics(id).size());
        } finally {
            executor.shutdown();
        }
    }
}
