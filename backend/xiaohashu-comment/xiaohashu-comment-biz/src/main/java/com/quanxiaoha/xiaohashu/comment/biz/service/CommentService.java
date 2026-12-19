package com.quanxiaoha.xiaohashu.comment.biz.service;

import com.quanxiaoha.framework.common.response.PageResponse;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.UnLikeCommentReqVO;
import com.quanxiaoha.xiaohashu.comment.biz.model.vo.*;
import org.springframework.stereotype.Component;


public interface CommentService {

    Response<?> publishComment(PublishCommentReqVO publishCommentReqVO);

    PageResponse<FindChildCommentItemRspVO> findChildCommentPageList(FindChildCommentPageListReqVO findChildCommentPageListReqVO);

    PageResponse<FindCommentItemRspVO> findCommentPageList(FindCommentPageListReqVO findCommentPageListReqVO);

    Response<?> likeComment(LikeCommentReqVO likeCommentReqVO);

    /**
     * 取消评论点赞
     * @param unLikeCommentReqVO
     * @return
     */
    Response<?> unlikeComment(UnLikeCommentReqVO unLikeCommentReqVO);

}
