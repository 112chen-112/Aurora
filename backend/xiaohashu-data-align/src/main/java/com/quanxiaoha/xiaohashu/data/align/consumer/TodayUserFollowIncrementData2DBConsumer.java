package com.quanxiaoha.xiaohashu.data.align.consumer;

import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.data.align.constants.MQConstants;
import com.quanxiaoha.xiaohashu.data.align.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.data.align.constants.TableConstants;
import com.quanxiaoha.xiaohashu.data.align.domain.mapper.InsertRecordMapper;
import com.quanxiaoha.xiaohashu.data.align.model.dto.CountFollowUnfollowMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Objects;


@Component
@RocketMQMessageListener(consumerGroup = "xiaohashu_group_data_align_" + MQConstants.TOPIC_COUNT_FOLLOWING, // Group 组
        topic = MQConstants.TOPIC_COUNT_FOLLOWING // 主题 Topic
)
@Slf4j
public class TodayUserFollowIncrementData2DBConsumer implements RocketMQListener<String>{
    @Resource
    private RedisTemplate<String,Object> redisTemplate;

    @Resource
    private InsertRecordMapper insertRecordMapper;

    @Value("${table.shards}")
    private Integer tableShards;

    @Override
    public void onMessage(String s) {

        CountFollowUnfollowMqDTO dto = JsonUtil.parseObjects(s, CountFollowUnfollowMqDTO.class);
        Long userId = dto.getUserId();
        Long targetUserId = dto.getTargetUserId();
        String date = LocalDate.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();

        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/bloom_today_user_follow_check.lua")));
        script.setResultType(Long.class);
        String userBloomKey = RedisKeyConstants.buildBloomUserFollowListKey(date);
        String targetUserBloomKey = RedisKeyConstants.buildBloomUserFansListKey(date);
        Long result = redisTemplate.execute(script, Collections.singletonList(userBloomKey), userId);
        RedisScript<Long> addBloomScript = RedisScript.of("return redis.call('BF.ADD',KEYS[1],ARGV[1])", Long.class);
        // 若布隆过滤器判断不存在（绝对正确）
        if (Objects.equals(result, 0L)) {
            insertRecordMapper.insert2DataAlignUserFollowingCountTempTable(
                    TableConstants.buildTableNameSuffix(date,userId%tableShards),userId);
            redisTemplate.execute(addBloomScript,Collections.singletonList(userBloomKey),userId);
        }
        result = redisTemplate.execute(script, Collections.singletonList(targetUserBloomKey), targetUserId);
        if (Objects.equals(result, 0L)) {

            insertRecordMapper.insert2DataAlignUserFansCountTempTable(
                    TableConstants.buildTableNameSuffix(date,targetUserId%tableShards),targetUserId);
            redisTemplate.execute(addBloomScript,Collections.singletonList(targetUserBloomKey),targetUserId);
        }
    }
}
