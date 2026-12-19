package com.quanxiaoha.xiaohashu.search.consumer;

import cn.hutool.core.collection.CollUtil;
import com.github.phantomthief.collection.BufferTrigger;
import com.google.common.collect.Lists;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.search.constants.MQConstants;
import com.quanxiaoha.xiaohashu.search.model.dto.NoteIndexRefreshMqDTO;
import com.quanxiaoha.xiaohashu.search.service.IndexSyncService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Component
@Slf4j
@RocketMQMessageListener(
        topic = MQConstants.TOPIC_NOTE_INDEX_REFRESH,
        consumerGroup = "xiaohashu_group_" + MQConstants.TOPIC_NOTE_INDEX_REFRESH
)
public class NoteIndexRefreshConsumer implements RocketMQListener<String> {

    @Resource
    private IndexSyncService indexSyncService;

    private final BufferTrigger<String> bufferTrigger = BufferTrigger.<String>batchBlocking()
            .bufferSize(50000)
            .batchSize(1000)
            .linger(Duration.ofSeconds(1))
            .setConsumerEx(this::consumeMessages)
            .build();

    @Override
    public void onMessage(String body) {
        bufferTrigger.enqueue(body);
    }

    private void consumeMessages(List<String> bodies) {
        log.info("==> 【搜索服务：笔记索引刷新】聚合消息, size: {}", bodies.size());

        List<NoteIndexRefreshMqDTO> refreshEvents = Lists.newArrayList();
        bodies.forEach(body -> {
            try {
                refreshEvents.addAll(JsonUtil.parseList(body, NoteIndexRefreshMqDTO.class));
            } catch (Exception e) {
                log.error("==> 【搜索服务：笔记索引刷新】解析消息失败, body: {}", body, e);
            }
        });

        if (CollUtil.isEmpty(refreshEvents)) {
            return;
        }

        Set<Long> noteIds = new LinkedHashSet<>();
        refreshEvents.forEach(event -> {
            if (event.getNoteId() != null && event.getNoteId() > 0) {
                noteIds.add(event.getNoteId());
            }
        });

        if (CollUtil.isEmpty(noteIds)) {
            return;
        }

        try {
            indexSyncService.syncNoteIndexBatch(List.copyOf(noteIds));
        } catch (IOException e) {
            throw new RuntimeException("笔记索引批量刷新失败", e);
        }
    }
}
