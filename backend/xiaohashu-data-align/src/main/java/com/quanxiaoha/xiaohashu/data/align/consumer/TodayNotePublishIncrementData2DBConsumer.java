package com.quanxiaoha.xiaohashu.data.align.consumer;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.data.align.constants.MQConstants;
import com.quanxiaoha.xiaohashu.data.align.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.data.align.constants.TableConstants;
import com.quanxiaoha.xiaohashu.data.align.domain.mapper.InsertRecordMapper;
import com.quanxiaoha.xiaohashu.data.align.model.dto.NoteOperateMqDTO;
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

/**
 * @author: 犬小哈
 * @date: 2024/8/9 11:52
 * @version: v1.0.0
 * @description: 日增量数据落库：笔记发布、删除
 **/
@Component
@RocketMQMessageListener(consumerGroup = "xiaohashu_group_data_align_" + MQConstants.TOPIC_NOTE_OPERATE, // Group 组
        topic = MQConstants.TOPIC_NOTE_OPERATE // 主题 Topic
)
@Slf4j
public class TodayNotePublishIncrementData2DBConsumer implements RocketMQListener<String> {

    @Resource
    private RedisTemplate<String,Object> redisTemplate;

    @Resource
    private InsertRecordMapper insertRecordMapper;

    @Value("${table.shards}")
    private Integer tableShards;


    @Override
    public void onMessage(String s) {
        NoteOperateMqDTO dto = JsonUtil.parseObjects(s,NoteOperateMqDTO.class);
        if(Objects.isNull(dto)) return;

        Long userId = dto.getCreatorId();
        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String bloomKey = RedisKeyConstants.buildBloomUserNoteOperateListKey(date);
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/bloom_today_user_note_publish_check.lua")));
        RedisScript<Long> addBloomScript = RedisScript.of("return redis.call('BF.ADD',KEYS[1],ARGV[1])", Long.class);

        String userHashKey = TableConstants.buildTableNameSuffix(date,userId%tableShards);
        Long result = redisTemplate.execute(script, Collections.singletonList(bloomKey), userId);
        if(Objects.equals(result,0L))
        {
            try{
                insertRecordMapper.insert2DataAlignUserCollectCountTempTable(userHashKey,userId);
            } catch (Exception e) {
                log.error("",e);
            }
            redisTemplate.execute(addBloomScript,Collections.singletonList(bloomKey),userId);
        }


    }
}
