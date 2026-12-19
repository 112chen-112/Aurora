package com.quanxiaoha.xiaohashu.count.biz.consumer;


import cn.hutool.core.collection.CollUtil;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.domain.mapper.NoteCountDOMapper;
import com.quanxiaoha.xiaohashu.count.biz.domain.mapper.UserCountDOMapper;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.AggregationCountCollectUnCollectNoteMqDTO;
import com.quanxiaoha.xiaohashu.count.biz.producer.NoteIndexRefreshProducer;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

@Component
@Slf4j
@RocketMQMessageListener(topic = MQConstants.TOPIC_COUNT_NOTE_COLLECT_2_DB,
        consumerGroup = "xiaohashu_group_"+MQConstants.TOPIC_COUNT_NOTE_COLLECT_2_DB)
public class CountNoteCollect2DBConsumer implements RocketMQListener<String> {

    @Resource
    private NoteCountDOMapper noteCountDOMapper;
    @Resource
    private TransactionTemplate transactionTemplate;

    @Resource
    private UserCountDOMapper userCountDOMapper;
    @Resource
    private NoteIndexRefreshProducer noteIndexRefreshProducer;

    @Override
    public void onMessage(String body) {
        List<AggregationCountCollectUnCollectNoteMqDTO> countList = null;
        try {
            countList = JsonUtil.parseList(body, AggregationCountCollectUnCollectNoteMqDTO.class);
        } catch (Exception e) {
            log.error("## 解析 JSON 字符串异常", e);
        }
        if(CollUtil.isNotEmpty(countList))
        {
            List<Long> refreshedNoteIds = new ArrayList<>();
            countList.forEach(item->{
                Long creatorId = item.getCreatorId();
                Long noteId = item.getNoteId();
                Integer count = item.getCount();
                Boolean success = transactionTemplate.execute(status -> {

                    try{
                        userCountDOMapper.insertOrUpdateCollectTotalByUserId(count,creatorId);
                        noteCountDOMapper.insertOrUpdateCollectTotalByNoteId(noteId,count);



                        return true;
                    }catch (Exception ex)
                    {
                        status.setRollbackOnly();
                        log.error("", ex);
                    }

                    return false;
                });
                if (Boolean.TRUE.equals(success) && count != null && count != 0) {
                    refreshedNoteIds.add(noteId);
                }


            });
            noteIndexRefreshProducer.send(refreshedNoteIds, "COLLECT_COUNT_CHANGED");
        }

    }
}
