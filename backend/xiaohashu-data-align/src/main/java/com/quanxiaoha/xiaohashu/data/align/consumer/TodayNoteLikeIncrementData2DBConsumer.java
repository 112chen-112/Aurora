package com.quanxiaoha.xiaohashu.data.align.consumer;


import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.data.align.constants.MQConstants;
import com.quanxiaoha.xiaohashu.data.align.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.data.align.constants.TableConstants;
import com.quanxiaoha.xiaohashu.data.align.domain.mapper.InsertRecordMapper;
import com.quanxiaoha.xiaohashu.data.align.model.dto.LikeAndUnLikeNoteMqDTO;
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
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Objects;

@Component
@RocketMQMessageListener(consumerGroup = "xiaohashu_group_data_align_" + MQConstants.TOPIC_COUNT_NOTE_LIKE, // Group 组
        topic = MQConstants.TOPIC_COUNT_NOTE_LIKE // 主题 Topic
)
@Slf4j
public class TodayNoteLikeIncrementData2DBConsumer implements RocketMQListener<String> {


    @Resource
    private RedisTemplate<String, Object> redisTemplate;

    @Value("${table.shards}")
    private int tableShards;

    @Resource
    private InsertRecordMapper insertRecordMapper;

    @Override
    public void onMessage(String body) {
        // 1. 布隆过滤器判断该日增量数据是否已经记录
        log.info("## TodayNoteLikeIncrementData2DBConsumer 消费到了 MQ: {}", body);
        LikeAndUnLikeNoteMqDTO dto = JsonUtil.parseObjects(body, LikeAndUnLikeNoteMqDTO.class);
        if(Objects.isNull(dto)) return;
        Long noteId = dto.getNoteId();
        Long creatorId = dto.getNoteCreatorId();
        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String userBloomKey = RedisKeyConstants.buildBloomUserNoteLikeUserIdListKey(date);
        String noteBloomKey = RedisKeyConstants.buildBloomUserNoteLikeNoteIdListKey(date);


        //通过两个布隆过滤器分别判断是否进行数据对齐，然后分别入库
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/bloom_today_note_like_check.lua")));
        script.setResultType(Long.class);

        RedisScript<Long> addBloomScript = RedisScript.of("return redis.call('BF.ADD',KEYS[1],ARGV[1])",Long.class);
        Long result = redisTemplate.execute(script, Collections.singletonList(noteBloomKey), noteId);
        if(Objects.equals(0L,result))//布隆过滤器没有就绝对没有，落库进行数据对齐，但是如果用户给同一个用户的
        {
            long noteIdHashKey = noteId%tableShards;
            // 将日增量变更数据，分别写入两张表
            try {
                // 将日增量变更数据落库
                // - t_data_align_note_like_count_temp_日期_分片序号
                insertRecordMapper.insert2DataAlignNoteLikeCountTempTable(TableConstants.buildTableNameSuffix(date, noteIdHashKey), noteId);
            } catch (Exception e) {
                log.error("", e);
            }

            redisTemplate.execute(addBloomScript,Collections.singletonList(noteBloomKey),noteId);
        }

        result = redisTemplate.execute(script,Collections.singletonList(userBloomKey),creatorId);
        if(Objects.equals(0L,result)){
            long userHashKey = creatorId%tableShards;
            try {
                // 将日增量变更数据落库
                // - t_data_align_note_like_count_temp_日期_分片序号
                insertRecordMapper.insert2DataAlignNoteLikeCountTempTable(TableConstants.buildTableNameSuffix(date, userHashKey), creatorId);
            } catch (Exception e) {
                log.error("", e);
            }
            redisTemplate.execute(addBloomScript,Collections.singletonList(userBloomKey),creatorId);

        }


    }


}
