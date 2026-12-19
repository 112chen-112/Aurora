package com.quanxiaoha.xiaohashu.data.align.domain.mapper;

import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SelectMapper {

    List<Long> selectBatchFromDataAlignFollowingCountTempTable(@Param("tableNameSuffix") String tableNameSuffix,@Param("batchSize") int batchSize);
    int selectCountFromFollowingTableByUserId(long userId);

    List<Long> selectBatchFromDANoteLikeCountTempTable(@Param("tableNameSuffix") String tableNameSuffix,@Param("batchSize") int batchSize);
    int selectCountFromNoteLikeTableByNoteId(long noteId);



    List<Long> selectBatchFromDAUserLikeCountTempTable(@Param("tableNameSuffix") String tableNameSuffix,@Param("batchSize") int batchSize);
}
