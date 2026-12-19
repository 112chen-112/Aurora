package com.quanxiaoha.xiaohashu.user.relation.biz;

import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.alibaba.nacos.shaded.com.google.common.util.concurrent.RateLimiter;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.user.relation.biz.consumer.FollowUnfollowConsumer;
import com.quanxiaoha.xiaohashu.user.relation.biz.contants.MQConstants;
import com.quanxiaoha.xiaohashu.user.relation.biz.domain.mapper.*;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.dto.FollowUserMqDTO;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.dto.UnfollowUserMqDTO;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Objects;
import static org.mockito.Mockito.*;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.vo.FindFollowingListReqVO;
import com.quanxiaoha.xiaohashu.user.relation.biz.model.vo.FindFansListReqVO;
import com.quanxiaoha.xiaohashu.user.relation.biz.service.Impl.RelationServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "AURORA_TEST_PORT", matches = "[0-9]+")
class CampusRelationMySqlTest {
    private DriverManagerDataSource source() {
        return new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + System.getenv("AURORA_TEST_PORT") +
                "/xiaohashu?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Shanghai",
                "campus_test", System.getenv("AURORA_TEST_PASSWORD"));
    }

    private Message event(String tag, Object dto) {
        Message message = new Message();
        message.setTags(tag);
        message.setBody(JsonUtil.toJsonString(dto).getBytes(StandardCharsets.UTF_8));
        return message;
    }

    @Test
    void replayedMessagesDoNotDoubleCount() throws Exception {
        var source = source();
        var db = new JdbcTemplate(source);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new PathMatchingResourcePatternResolver().getResources("classpath:mapper/*DOMapper.xml"));
        var sessions = new SqlSessionTemplate(Objects.requireNonNull(factory.getObject()));
        var consumer = new FollowUnfollowConsumer();
        var broker = mock(RocketMQTemplate.class);
        ReflectionTestUtils.setField(consumer, "rocketMQTemplate", broker);
        ReflectionTestUtils.setField(consumer, "redisTemplate", mock(RedisTemplate.class, RETURNS_DEEP_STUBS));
        ReflectionTestUtils.setField(consumer, "transactionTemplate", new TransactionTemplate(new DataSourceTransactionManager(source)));
        ReflectionTestUtils.setField(consumer, "followingDOMapper", sessions.getMapper(FollowingDOMapper.class));
        ReflectionTestUtils.setField(consumer, "fansDOMapper", sessions.getMapper(FansDOMapper.class));
        ReflectionTestUtils.setField(consumer, "rateLimiter", RateLimiter.create(1000));
        var follow = event(MQConstants.TAG_FOLLOW, FollowUserMqDTO.builder()
                .userId(101L).followUserId(102L).createTime(LocalDateTime.now()).build());
        var unfollow = event(MQConstants.TAG_UNFOLLOW, UnfollowUserMqDTO.builder()
                .userId(101L).unfollowUserId(102L).createTime(LocalDateTime.now()).build());
        consumer.onMessage(follow);
        consumer.onMessage(follow);
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM t_following WHERE user_id=101 AND following_user_id=102", Integer.class));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM t_fans WHERE user_id=102 AND fans_user_id=101", Integer.class));
        assertEquals(2, mockingDetails(broker).getInvocations().size());
        consumer.onMessage(unfollow);
        consumer.onMessage(unfollow);
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM t_following WHERE user_id=101 AND following_user_id=102", Integer.class));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM t_fans WHERE user_id=102 AND fans_user_id=101", Integer.class));
        assertEquals(4, mockingDetails(broker).getInvocations().size());
    }

    @Test
    void followingIsRelativeToTheViewer() {
        var source = source();
        var service = new RelationServiceImpl();
        var db = new JdbcTemplate(source);
        ReflectionTestUtils.setField(service, "db", db);
        var page = FindFollowingListReqVO.builder().userId(102L).pageNo(1).build();
        try {
            LoginUserContextHolder.setUserId(102L);
            assertTrue(service.findFollowingList(page).getData().get(0).isFollowing());
            LoginUserContextHolder.setUserId(101L);
            assertFalse(service.findFollowingList(page).getData().get(0).isFollowing());
            var fans = service.findFansList(FindFansListReqVO.builder().userId(101L).pageNo(1).build());
            assertEquals(2, fans.getTotalCount());
            var member = fans.getData().stream().filter(f -> f.getUserId().equals(102L)).findFirst().orElseThrow();
            assertEquals(1L, member.getNoteTotal());
            assertFalse(member.isFollowing());
        } finally {
            LoginUserContextHolder.delete();
        }
    }
}
