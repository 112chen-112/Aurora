package com.quanxiaoha.xiaohashu.data.align.domain.mapper;

import org.apache.ibatis.annotations.Param;

public interface UpdateMapper {


    void updateUserFollowTotal(@Param("followTotal") int followTotal,@Param("userId")Long userId);

    void updateNoteLikeTotal(@Param("likeTotal") int likeTotal,@Param("noteId")Long noteId);

}
