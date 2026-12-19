package com.quanxiaoha.xiaohashu.comment.biz.domain.mapper;

import com.quanxiaoha.xiaohashu.comment.biz.domain.dataobject.MqRetryMessageDO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface MqRetryMessageDOMapper {

    int insertIgnore(MqRetryMessageDO record);

    List<MqRetryMessageDO> selectPendingMessages(@Param("now") LocalDateTime now,
                                                @Param("limit") int limit);

    int markSending(@Param("id") Long id,
                    @Param("expectStatus") Integer expectStatus,
                    @Param("targetStatus") Integer targetStatus,
                    @Param("updateTime") LocalDateTime updateTime);

    int markSuccess(@Param("id") Long id,
                    @Param("status") Integer status,
                    @Param("updateTime") LocalDateTime updateTime);

    int markRetry(@Param("id") Long id,
                  @Param("status") Integer status,
                  @Param("retryCount") Integer retryCount,
                  @Param("nextRetryTime") LocalDateTime nextRetryTime,
                  @Param("lastError") String lastError,
                  @Param("updateTime") LocalDateTime updateTime);

    int markDead(@Param("id") Long id,
                 @Param("status") Integer status,
                 @Param("retryCount") Integer retryCount,
                 @Param("lastError") String lastError,
                 @Param("updateTime") LocalDateTime updateTime);
}
