package com.quanxiaoha.xiaohashu.data.align.domain.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;


public interface InsertRecordMapper {

    void insert2DataAlignNoteLikeCountTempTable(@Param("tableNameSuffix")String tableNameSuffix,@Param("noteId") Long noteId);
    void insert2DataAlignUserLikeCountTempTable(@Param("tableNameSuffix")String tableNameSuffix,@Param("noteId") Long userId);


    void insert2DataAlignNoteCollectCountTempTable(@Param("tableNameSuffix")String tableNameSuffix,@Param("noteId") Long noteId);
    void insert2DataAlignUserCollectCountTempTable(@Param("tableNameSuffix")String tableNameSuffix,@Param("noteId") Long userId);

    void insert2DataAlignUserNotePublishCountTempTable(@Param("tableNameSuffix") String tableNameSuffix, @Param("userId") Long userId);

    void insert2DataAlignUserFollowingCountTempTable(@Param("tableNameSuffix") String tableNameSuffix, @Param("userId") Long userId);
    void insert2DataAlignUserFansCountTempTable(@Param("tableNameSuffix") String tableNameSuffix, @Param("userId") Long userId);
}
