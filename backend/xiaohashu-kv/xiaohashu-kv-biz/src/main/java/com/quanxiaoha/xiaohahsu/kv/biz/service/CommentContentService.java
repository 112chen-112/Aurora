package com.quanxiaoha.xiaohahsu.kv.biz.service;

import com.quanxiaoha.xiaohashu.kv.dto.req.DeleteCommentContentReqDTO;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.kv.dto.req.BatchAddCommentContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.BatchFindCommentContentReqDTO;


public interface CommentContentService {


    public Response<?> batchAddCommentContent(BatchAddCommentContentReqDTO batchAddCommentContentReqDTO);

    public Response<?> batchFindCommentContent(BatchFindCommentContentReqDTO batchFindCommentContentReqDTO);

    Response<?> deleteCommentContent(DeleteCommentContentReqDTO request);
}
