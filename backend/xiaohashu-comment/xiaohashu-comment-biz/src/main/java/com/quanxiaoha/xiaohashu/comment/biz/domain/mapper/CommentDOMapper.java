package com.quanxiaoha.xiaohashu.comment.biz.domain.mapper;

import com.quanxiaoha.xiaohashu.comment.biz.domain.dataobject.CommentDO;
import com.quanxiaoha.xiaohashu.comment.biz.model.bo.CommentBO;
import com.quanxiaoha.xiaohashu.comment.biz.model.bo.CommentHeatBO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface CommentDOMapper {
    int deleteByPrimaryKey(Long id);

    int insert(CommentDO record);

    int insertSelective(CommentDO record);

    CommentDO selectByPrimaryKey(Long id);

    int updateByPrimaryKeySelective(CommentDO record);

    int updateByPrimaryKey(CommentDO record);

    List<CommentDO> selectByCommentIds(@Param("commentIds") List<Long> commentIds);

    List<CommentDO> lockByIds(@Param("ids") List<Long> ids);

    int batchInsert(@Param("comments") List<CommentBO> comments);

    Long selectChildCommentTotalById(Long commentId);

    int batchUpdateHeatByCommentIds(@Param("commentIds") List<Long> commentIds,
                                    @Param("commentHeatBOS") List<CommentHeatBO> commentHeatBOS);

    int updateFirstReplyCommentIdByPrimaryKey(@Param("firstReplyCommentId") Long firstReplyCommentId,
                                              @Param("id") Long id);

    CommentDO selectEarliestByParentId(Long parentId);

//    List<CommentDO> selectChildPageList(@Param("parentId") Long parentId,
//                                        @Param("offset") long offset,
//                                        @Param("pageSize") long pageSize);
    List<CommentDO> selectPageList(@Param("noteId") Long noteId,
                               @Param("offset") long offset,
                               @Param("pageSize") long pageSize);

    List<CommentDO> selectTwoLevelCommentByIds(@Param("commentIds") List<Long> commentIds);

    List<CommentDO> selectHeatComments(Long noteId);

    List<CommentDO> selectChildPageList(@Param("parentId") long parentId,
                                        @Param("offset") long offset,
                                        @Param("pageSize") long pageSize);

    List<CommentDO> selectCommentCountByIds(@Param("commentIds") List<Long> commentIds);

    List<CommentDO> selectChildCommentsByParentIdAndLimit(@Param("parentId") Long parentId,
                                                          @Param("limit") int limit);


}