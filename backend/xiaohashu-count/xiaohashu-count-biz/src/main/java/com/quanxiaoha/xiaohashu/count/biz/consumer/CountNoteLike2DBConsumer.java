package com.quanxiaoha.xiaohashu.count.biz.consumer;


import cn.hutool.core.collection.CollUtil;
import com.alibaba.nacos.shaded.com.google.common.util.concurrent.RateLimiter;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.count.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.count.biz.domain.mapper.NoteCountDOMapper;
import com.quanxiaoha.xiaohashu.count.biz.domain.mapper.UserCountDOMapper;
import com.quanxiaoha.xiaohashu.count.biz.model.dto.AggregationCountLikeUnlikeNoteMqDTO;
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
@RocketMQMessageListener(topic = MQConstants.TOPIC_COUNT_LIKES_2_DB,
consumerGroup = "xiaohashu_"+MQConstants.TOPIC_COUNT_LIKES_2_DB)
@Slf4j
public class CountNoteLike2DBConsumer implements RocketMQListener<String> {

    @Resource
    private NoteCountDOMapper noteCountDOMapper;
    private RateLimiter rateLimiter = RateLimiter.create(5000);
    @Resource
    private TransactionTemplate transactionTemplate;
    @Resource
    private UserCountDOMapper userCountDOMapper;
    @Resource
    private NoteIndexRefreshProducer noteIndexRefreshProducer;

    @Override
    public void onMessage(String body) {
        rateLimiter.acquire();
        log.info("## 消费到了 MQ 【计数: 笔记点赞数入库】, {}...", body);

        List<AggregationCountLikeUnlikeNoteMqDTO> countList = null;
        try {
            countList = JsonUtil.parseList(body, AggregationCountLikeUnlikeNoteMqDTO.class);
        } catch (Exception e) {
            log.error("## 解析 JSON 字符串异常", e);
        }
        if(CollUtil.isNotEmpty(countList))
        {
            List<Long> refreshedNoteIds = new ArrayList<>();
            countList.forEach(item ->{
                Long creatorId = item.getCreatorId();
                Long noteId = item.getNoteId();
                Integer count = item.getCount();

                Boolean success = transactionTemplate.execute(status -> {
                    try {
                        noteCountDOMapper.insertOrUpdateNoteLikeCount(noteId, count);
                        userCountDOMapper.insertOrUpdateLikeTotalByUserId(count, creatorId);
                        return true;
                    } catch (Exception ex) {
                        status.setRollbackOnly(); // 标记事务为回滚
                        log.error("", ex);
                    }
                    return false;
                });
                if (Boolean.TRUE.equals(success) && count != null && count != 0) {
                    refreshedNoteIds.add(noteId);
                }
            });
            noteIndexRefreshProducer.send(refreshedNoteIds, "LIKE_COUNT_CHANGED");
        }
    }
}
