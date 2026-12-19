package com.quanxiaoha.xiaohashu.search.domain.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface SelectMapper {

    List<Map<String, Object>> selectEsNoteIndexData(@Param("noteId") Long noteId, @Param("userId") Long userId);

    List<Map<String, Object>> selectEsNoteIndexDataByNoteIds(@Param("noteIds") List<Long> noteIds);

    List<Map<String, Object>> selectEsUserIndexData(@Param("userId") Long userId);

    List<Map<String, Object>> selectEsUserIndexDataByUserIds(@Param("userIds") List<Long> userIds);
}
