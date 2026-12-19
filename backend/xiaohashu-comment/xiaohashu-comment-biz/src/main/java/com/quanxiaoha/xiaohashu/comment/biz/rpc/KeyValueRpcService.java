package com.quanxiaoha.xiaohashu.comment.biz.rpc;

import com.google.common.collect.Lists;
import com.quanxiaoha.framework.common.constants.DateConstants;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.comment.biz.model.bo.CommentBO;
import com.quanxiaoha.xiaohashu.kv.api.KeyValueFeignApi;
import com.quanxiaoha.xiaohashu.kv.dto.req.BatchAddCommentContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.BatchFindCommentContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.CommentContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.FindCommentContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.resp.FindCommentContentRspDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

@Component
public class KeyValueRpcService {

    @Resource
    private KeyValueFeignApi keyValueFeignApi;

    public boolean batchSaveCommentContent(List<CommentBO> commentBOS)
    {

        List<CommentContentReqDTO> dtos = Lists.newArrayList();
        List<CommentContentReqDTO> comments = commentBOS.stream().map(commentBO ->
                CommentContentReqDTO.builder().contentId(commentBO.getContentUuid())
                        .content(commentBO.getContent())
                        .noteId(commentBO.getNoteId())
                        .yearMonth(commentBO.getCreateTime().format(DateConstants.DATE_FORMAT_Y_M))
                        .build()).toList();

        BatchAddCommentContentReqDTO batchAddCommentContentReqDTO = BatchAddCommentContentReqDTO.builder()
                .comments(comments).build();

        Response<?> r = keyValueFeignApi.batchAddCommentContent(batchAddCommentContentReqDTO);
        if (!r.isSuccess()) {
            throw new RuntimeException("批量保存评论内容失败");
        }
        return true;

    }

    public List<FindCommentContentRspDTO> batchFindCommentContent(Long noteId,List<FindCommentContentReqDTO> findCommentContentReqDTOS)
    {
        if (findCommentContentReqDTOS.isEmpty()) return List.of();
        BatchFindCommentContentReqDTO batchFindCommentContentReqDTO = BatchFindCommentContentReqDTO
                .builder()
                .commentContentKeys(findCommentContentReqDTOS)
                .noteId(noteId)
                .build();

        Response<List<FindCommentContentRspDTO>> r = keyValueFeignApi.batchFindCommentContent(batchFindCommentContentReqDTO);
        if(Objects.isNull(r)||!r.isSuccess())
        {
            return null;
        }
        return r.getData();

    }


}
