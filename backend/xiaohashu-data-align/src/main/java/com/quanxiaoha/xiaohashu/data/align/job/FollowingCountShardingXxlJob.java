package com.quanxiaoha.xiaohashu.data.align.job;

import cn.hutool.core.collection.CollUtil;
import com.quanxiaoha.xiaohashu.data.align.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.data.align.constants.TableConstants;
import com.quanxiaoha.xiaohashu.data.align.domain.mapper.DeleteTableMapper;
import com.quanxiaoha.xiaohashu.data.align.domain.mapper.SelectMapper;
import com.quanxiaoha.xiaohashu.data.align.domain.mapper.UpdateMapper;
import com.quanxiaoha.xiaohashu.data.align.rpc.SearchRpcService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Component
public class FollowingCountShardingXxlJob {


    @Resource
    private SelectMapper selectMapper;

    @Resource
    private UpdateMapper updateMapper;
    @Resource
    private RedisTemplate<String, Object> redisTemplate;
    @Resource
    private SearchRpcService searchRpcService;
    @Autowired
    private DeleteTableMapper deleteTableMapper;

    @XxlJob("followingCountShardingJobHandler")
    public void followingCountShardingJobHandler() throws Exception
    {
        int shardIndex = XxlJobHelper.getShardIndex();
        int shardTotal = XxlJobHelper.getShardTotal();

        XxlJobHelper.log("=================> 开始定时分片广播任务：对当日发生变更的用户关注数进行对齐");
        XxlJobHelper.log("分片参数：当前分片序号 = {}, 总分片数 = {}", shardIndex, shardTotal);

        log.info("分片参数：当前分片序号 = {}, 总分片数 = {}", shardIndex, shardTotal);

        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String suffix = TableConstants.buildTableNameSuffix(date, (long) shardIndex);
        int batchSize = 1000;
        int processedTotal = 0;

        // TODO 1. 分批次查询 t_data_align_following_count_temp_日期_分片序号，如一批次查询 1000 条，直到全部查询完成
        for(;;)
        {
            List<Long> ids = selectMapper.selectBatchFromDataAlignFollowingCountTempTable(suffix, batchSize);
            if(CollUtil.isEmpty(ids)) break;
            ids.forEach(userId->{
                int followingTotal = selectMapper.selectCountFromFollowingTableByUserId(userId);

                //TODO更新following_count和redis缓存
                updateMapper.updateUserFollowTotal(followingTotal,userId);

                String redisKey = RedisKeyConstants.buildCountUserKey(userId);
                if(redisTemplate.hasKey(redisKey)) {
                    redisTemplate.opsForHash().put(redisKey, RedisKeyConstants.FIELD_FOLLOWING_TOTAL, followingTotal);
                }
                searchRpcService.rebuildUserDocument(userId);

            });
            // TODO: 批量物理删除这一批次记录
            deleteTableMapper.deleteBatchFromDAUserFollowingTempTable(suffix,ids);
            processedTotal+=ids.size();



        }

        XxlJobHelper.log("=================> 结束定时分片广播任务：对当日发生变更的用户关注数进行对齐，共对齐记录数：{}", processedTotal);

    }

}
