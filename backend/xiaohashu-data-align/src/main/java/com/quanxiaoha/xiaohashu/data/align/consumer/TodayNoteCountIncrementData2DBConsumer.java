package com.quanxiaoha.xiaohashu.data.align.consumer;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.data.align.constants.MQConstants;
import com.quanxiaoha.xiaohashu.data.align.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.data.align.constants.TableConstants;
import com.quanxiaoha.xiaohashu.data.align.domain.mapper.InsertRecordMapper;
import com.quanxiaoha.xiaohashu.data.align.model.dto.CollectUnCollectNoteMqDTO;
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
@RocketMQMessageListener(consumerGroup = "xiaohashu_group_data_align_" + MQConstants.TOPIC_COUNT_NOTE_COLLECT, // Group 组
        topic = MQConstants.TOPIC_COUNT_NOTE_LIKE // 主题 Topic
)
@Slf4j
public class TodayNoteCountIncrementData2DBConsumer implements RocketMQListener<String> {


    @Resource
    private RedisTemplate<String, Object> redisTemplate;

    @Value("${table.shards}")
    private int tableShards;

    @Resource
    private InsertRecordMapper insertRecordMapper;


    @Override
    public void onMessage(String s) {

        CollectUnCollectNoteMqDTO dto = JsonUtil.parseObjects(s,CollectUnCollectNoteMqDTO.class);
        if(Objects.isNull(dto)) return;
        Long creatorId = dto.getNoteCreatorId();
        Long noteId = dto.getNoteId();
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/bloom_today_note_collect_check.lua")));
        script.setResultType(Long.class);

        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String userBloomKey = RedisKeyConstants.buildBloomUserNoteCollectUserIdListKey(date);
        String noteBloomKey = RedisKeyConstants.buildBloomUserNoteCollectNoteIdListKey(date);
        RedisScript<Long> addBloomScript = RedisScript.of("return redis.call('BF.ADD',KEYS[1],ARGV[1])",Long.class);

        String userHashKey = TableConstants.buildTableNameSuffix(date,creatorId%tableShards);
        String noteHashKey = TableConstants.buildTableNameSuffix(date,noteId%tableShards);
        Long result = redisTemplate.execute(script, Collections.singletonList(userBloomKey), creatorId);
        if(Objects.equals(result,0L))
        {
            try{
                insertRecordMapper.insert2DataAlignUserCollectCountTempTable(userHashKey,creatorId);

            }catch (Exception e)
            {
                log.error("",e);
            }
            redisTemplate.execute(addBloomScript,Collections.singletonList(userBloomKey),creatorId);
        }
        result =redisTemplate.execute(script, Collections.singletonList(noteBloomKey), noteId);
        if(Objects.equals(result,0L)){
            try{
                insertRecordMapper.insert2DataAlignUserCollectCountTempTable(noteHashKey,noteId);

            }catch (Exception e)
            {
                log.error("",e);
            }
            redisTemplate.execute(addBloomScript,Collections.singletonList(noteBloomKey),noteId);
        }
    }
}


