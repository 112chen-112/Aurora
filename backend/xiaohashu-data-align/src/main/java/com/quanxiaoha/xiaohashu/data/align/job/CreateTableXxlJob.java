package com.quanxiaoha.xiaohashu.data.align.job;

import com.quanxiaoha.xiaohashu.data.align.constants.TableConstants;
import com.quanxiaoha.xiaohashu.data.align.domain.mapper.CreateTableMapper;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Component
public class CreateTableXxlJob {

    @Resource
    private CreateTableMapper createTableMapper;

    @Value("${table.shards}")
    private int tableShards;

    @XxlJob("createTableJobHandler")
    public void createTableJobHandler() throws Exception{
        String date = LocalDate.now().plusDays(1)
                .format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        XxlJobHelper.log("## 开始创建日增量数据表，日期: {}...", date);
        for(long hashKey = 0L;hashKey<tableShards;hashKey++)
        {
            String tableNameSuffix = TableConstants.buildTableNameSuffix(date,hashKey);
            createTableMapper.createDataAlignFollowingCountTempTable(tableNameSuffix);
            createTableMapper.createDataAlignFollowingCountTempTable(tableNameSuffix);
            createTableMapper.createDataAlignFansCountTempTable(tableNameSuffix);
            createTableMapper.createDataAlignNoteCollectCountTempTable(tableNameSuffix);
            createTableMapper.createDataAlignUserCollectCountTempTable(tableNameSuffix);
            createTableMapper.createDataAlignUserLikeCountTempTable(tableNameSuffix);
            createTableMapper.createDataAlignNoteLikeCountTempTable(tableNameSuffix);
            createTableMapper.createDataAlignNotePublishCountTempTable(tableNameSuffix);
        }
        XxlJobHelper.log("## 结束创建日增量数据表，日期: {}...", date);

    }
}
