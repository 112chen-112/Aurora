package com.quanxiaoha.xiaohashu.count.biz.domain.mapper;

import com.quanxiaoha.xiaohashu.count.biz.domain.dataobject.UserCountDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface UserCountDOMapper {
    int deleteByPrimaryKey(Long id);

    int insert(UserCountDO record);

    int insertSelective(UserCountDO record);

    UserCountDO selectByPrimaryKey(Long id);

    int updateByPrimaryKeySelective(UserCountDO record);

    int updateByPrimaryKey(UserCountDO record);

    int insertOrUpdateFansCountByUserId(@Param("count") Integer count,@Param("userId") Long userId);

    int insertOrUpdateFollowingCountByUserId(@Param("count") Integer count,
                                             @Param("userId") Long userId);
    int insertOrUpdateLikeTotalByUserId(@Param("count") Integer count,
                                        @Param("userId") Long userId);
    int insertOrUpdateCollectTotalByUserId(@Param("count") Integer count,
                                        @Param("userId") Long userId);

    int insertOrUpdateNoteCountByUserId(@Param("userId") Long useId,
                                        @Param("count") Integer count);
}