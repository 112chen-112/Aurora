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
public class NoteLikeCountShardingXxlJob {

    @Resource
    private SelectMapper selectMapper;

    @Resource
    private UpdateMapper updateMapper;
    private RedisTemplate<String, Object> redisTemplate;
    @Autowired
    private DeleteTableMapper deleteTableMapper;

    @Resource
    private SearchRpcService searchRpcService;
    
    @XxlJob("noteLikeCountShardingJobHandler")
    public void noteLikeCountShardingJobHandler()
    {
        int shardIndex = XxlJobHelper.getShardIndex();
        int shardTotal = XxlJobHelper.getShardTotal();


        XxlJobHelper.log("=================> 开始定时分片广播任务：对当日发生变更的笔记点赞数数进行对齐");
        XxlJobHelper.log("分片参数：当前分片序号 = {}, 总分片数 = {}", shardIndex, shardTotal);

        log.info("分片参数：当前分片序号 = {}, 总分片数 = {}", shardIndex, shardTotal);
        int batchSize = 1000;
        int processedSize = 0;
        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String suffix = TableConstants.buildTableNameSuffix(date,(long)shardIndex);
        //对齐笔记点赞数,这个定时任务只负责对齐笔记获得的点赞，不负责用户获得的点赞。
        for(;;)
        {
            //先从DA表里查出点赞数变更过的noteids
            List<Long> noteIds = selectMapper.selectBatchFromDANoteLikeCountTempTable(suffix,batchSize);
            if(CollUtil.isEmpty(noteIds)) break;

            noteIds.forEach(noteId->{

                //从noteLike里面count(*)得到这个笔记的点赞数
                int count = selectMapper.selectCountFromNoteLikeTableByNoteId(noteId);

                //更新note count 的like字段
                updateMapper.updateNoteLikeTotal(count,noteId);

                //更新redis缓存
                String redisKey = RedisKeyConstants.buildCountNoteKey(noteId);
                if(redisTemplate.hasKey(redisKey))
                {
                    redisTemplate.opsForHash().put(redisKey,RedisKeyConstants.FIELD_LIKE_TOTAL,count);
                }

                searchRpcService.rebuildNoteDocument(noteId);

            });
            //物理批删DA表
            deleteTableMapper.deleteBatchFromDANoteLikeTempTable(suffix,noteIds);

            processedSize+= noteIds.size();

        }
        XxlJobHelper.log("=================> 结束定时分片广播任务：对当日发生变更的用户关注数进行对齐，共对齐记录数：{}", processedSize);


    }
    
    
    
}
