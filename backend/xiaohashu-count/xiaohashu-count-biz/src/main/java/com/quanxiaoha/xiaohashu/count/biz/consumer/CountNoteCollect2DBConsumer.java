package com.quanxiaoha.xiaohashu.count.biz.consumer;

import com.quanxiaoha.xiaohashu.count.biz.service.NoteCountRefresh;
import com.google.common.util.concurrent.RateLimiter;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.AggregationCountCollectUnCollectNoteMqDTO;
import com.quanxiaoha.xiaohashu.count.biz.producer.NoteIndexRefreshProducer;
import jakarta.annotation.Resource;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RocketMQMessageListener(topic = MQConstants.TOPIC_COUNT_NOTE_COLLECT_2_DB,
        consumerGroup = "xiaohashu_group_"+MQConstants.TOPIC_COUNT_NOTE_COLLECT_2_DB)
public class CountNoteCollect2DBConsumer implements RocketMQListener<String> {

    @Resource
    private NoteCountRefresh totals;
    @Resource
    private NoteIndexRefreshProducer noteIndexRefreshProducer;
    private final RateLimiter rateLimiter = RateLimiter.create(5000);

    @Override
    public void onMessage(String body) {
        rateLimiter.acquire();
        List<AggregationCountCollectUnCollectNoteMqDTO> items;
        try {
            items = JsonUtil.parseList(body, AggregationCountCollectUnCollectNoteMqDTO.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("无法解析笔记计数消息", e);
        }
        if (items == null || items.isEmpty()) return;
        List<Long> noteIds = items.stream().map(AggregationCountCollectUnCollectNoteMqDTO::getNoteId).distinct().toList();
        noteIds.forEach(totals::refresh);
        noteIndexRefreshProducer.send(noteIds, "COLLECT_COUNT_CHANGED");
    }
}
