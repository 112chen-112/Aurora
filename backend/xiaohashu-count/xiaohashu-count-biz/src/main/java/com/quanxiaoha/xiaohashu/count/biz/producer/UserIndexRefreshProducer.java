package com.quanxiaoha.xiaohashu.count.biz.producer;

import cn.hutool.core.collection.CollUtil;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.UserIndexRefreshMqDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
public class UserIndexRefreshProducer {

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    public void send(List<UserIndexRefreshMqDTO> dtos) {
        if (CollUtil.isEmpty(dtos)) {
            return;
        }

        String body = JsonUtil.toJsonString(dtos);
        log.info("==> MQ 发送用户索引刷新消息, body: {}", body);
        rocketMQTemplate.asyncSend(MQConstants.TOPIC_USER_INDEX_REFRESH, body, null);
    }
}
