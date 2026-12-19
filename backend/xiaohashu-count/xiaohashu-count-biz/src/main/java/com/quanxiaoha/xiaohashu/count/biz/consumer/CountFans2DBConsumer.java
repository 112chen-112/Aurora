package com.quanxiaoha.xiaohashu.count.biz.consumer;


import cn.hutool.core.collection.CollUtil;
import com.alibaba.nacos.shaded.com.google.common.util.concurrent.RateLimiter;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.domain.mapper.UserCountDOMapper;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.UserIndexRefreshMqDTO;
import com.quanxiaoha.xiaohashu.count.biz.producer.UserIndexRefreshProducer;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
@RocketMQMessageListener(topic = MQConstants.TOPIC_COUNT_FANS_2_DB,
consumerGroup = "xiaohashu_group_"+MQConstants.TOPIC_COUNT_FANS_2_DB)
public class CountFans2DBConsumer implements RocketMQListener<String> {

    @Resource
    private UserCountDOMapper userCountDOMapper;

    @Resource
    private UserIndexRefreshProducer userIndexRefreshProducer;

    private RateLimiter rateLimiter = RateLimiter.create(1000);

    @Override
    public void onMessage(String body) {
        rateLimiter.acquire();
        log.info("## 消费到了 MQ 【计数: 粉丝数入库】 {}...", body);

        Map<Long, Integer> m = JsonUtil.parseMap(body, Long.class, Integer.class);
        if(CollUtil.isNotEmpty(m)) {
            List<UserIndexRefreshMqDTO> refreshDtos = new ArrayList<>();
            m.forEach((k, v) -> {
                userCountDOMapper.insertOrUpdateFansCountByUserId(v, k);
                if (v != null && v != 0) {
                    refreshDtos.add(UserIndexRefreshMqDTO.builder()
                            .userId(k)
                            .reason("FANS_COUNT_CHANGED")
                            .timestamp(System.currentTimeMillis())
                            .build());
                }
            });
            userIndexRefreshProducer.send(refreshDtos);
        }

    }
}
