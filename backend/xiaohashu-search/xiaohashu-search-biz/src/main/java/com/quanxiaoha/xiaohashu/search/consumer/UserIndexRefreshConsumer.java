package com.quanxiaoha.xiaohashu.search.consumer;

import com.github.phantomthief.collection.BufferTrigger;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.search.constants.MQConstants;
import com.quanxiaoha.xiaohashu.search.model.dto.UserIndexRefreshMqDTO;
import com.quanxiaoha.xiaohashu.search.service.IndexSyncService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Component
@Slf4j
@RocketMQMessageListener(topic = MQConstants.TOPIC_USER_INDEX_REFRESH,
        consumerGroup = "xiaohashu_group_" + MQConstants.TOPIC_USER_INDEX_REFRESH)
public class UserIndexRefreshConsumer implements RocketMQListener<String> {

    private final IndexSyncService indexSyncService;

    private final BufferTrigger<String> bufferTrigger;

    public UserIndexRefreshConsumer(IndexSyncService indexSyncService) {
        this.indexSyncService = indexSyncService;
        this.bufferTrigger = BufferTrigger.<String>batchBlocking()
                .bufferSize(50_000)
                .batchSize(1_000)
                .linger(Duration.ofSeconds(1))
                .setConsumerEx(this::consumeMessages)
                .build();
    }

    @Override
    public void onMessage(String body) {
        log.info("==> 消费到 MQ 【用户索引刷新】, body: {}", body);
        bufferTrigger.enqueue(body);
    }

    private void consumeMessages(List<String> bodies) throws Exception {
        Set<Long> userIds = new LinkedHashSet<>();
        for (String body : bodies) {
            List<UserIndexRefreshMqDTO> dtos = JsonUtil.parseList(body, UserIndexRefreshMqDTO.class);
            if (dtos == null) {
                continue;
            }
            for (UserIndexRefreshMqDTO dto : dtos) {
                if (dto != null && dto.getUserId() != null && dto.getUserId() > 0) {
                    userIds.add(dto.getUserId());
                }
            }
        }

        if (userIds.isEmpty()) {
            return;
        }

        indexSyncService.syncUserIndexBatch(List.copyOf(userIds));
    }

    @PreDestroy
    public void close() {
        bufferTrigger.close();
    }
}
