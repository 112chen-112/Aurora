package com.quanxiaoha.xiaohahsu.kv.biz.service.Impl;

import cn.hutool.core.collection.CollUtil;
import com.google.common.collect.Lists;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohahsu.kv.biz.domain.dataobject.CommentContentDO;
import com.quanxiaoha.xiaohahsu.kv.biz.domain.dataobject.CommentContentPrimaryKey;
import com.quanxiaoha.xiaohahsu.kv.biz.repository.CommentContentRepository;
import com.quanxiaoha.xiaohahsu.kv.biz.service.CommentContentService;
import com.quanxiaoha.xiaohashu.kv.dto.req.BatchAddCommentContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.BatchFindCommentContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.CommentContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.FindCommentContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.resp.FindCommentContentRspDTO;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.cassandra.core.CassandraTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class CommentContentServiceImpl implements CommentContentService {


    @Resource
    private CassandraTemplate cassandraTemplate;
    @Autowired
    private CommentContentRepository commentContentRepository;

    @Override
    public Response<?> batchAddCommentContent(BatchAddCommentContentReqDTO batchAddCommentContentReqDTO) {
        List<CommentContentReqDTO> comments = batchAddCommentContentReqDTO.getComments();

        List<CommentContentDO> contentDOS = comments.stream().map(comment -> {
            CommentContentPrimaryKey key = CommentContentPrimaryKey
                    .builder()
                    .contentId(UUID.fromString(comment.getContentId()))
                    .noteId(comment.getNoteId())
                    .yearMonth(comment.getYearMonth())
                    .build();

            CommentContentDO contentDO = CommentContentDO
                    .builder()
                    .content(comment.getContent())
                    .primaryKey(key)
                    .build();

            return contentDO;
        }).toList();
        cassandraTemplate.batchOps().insert(contentDOS).execute();
        return Response.success();
    }

    @Override
    public Response<?> batchFindCommentContent(BatchFindCommentContentReqDTO batchFindCommentContentReqDTO) {

        List<FindCommentContentReqDTO> commentContentKeys = batchFindCommentContentReqDTO.getCommentContentKeys();
        Long noteId = batchFindCommentContentReqDTO.getNoteId();

        List<String> yearMonths = commentContentKeys.stream().map(FindCommentContentReqDTO::getYearMonth).distinct().toList();
        List<UUID> contentIds = commentContentKeys.stream().map(k->UUID.fromString(k.getContentId()))
                .distinct().toList();
        List<CommentContentDO> commentContentDOS = commentContentRepository.findByPrimaryKeyNoteIdAndPrimaryKeyYearMonthAndPrimaryKeyContentIdIn(
                noteId,
                yearMonths,
                contentIds
        );

        List<FindCommentContentRspDTO> r = Lists.newArrayList();
        if(CollUtil.isNotEmpty(commentContentDOS))
        {
            commentContentDOS.forEach(commentContentDO -> {
                FindCommentContentRspDTO f = FindCommentContentRspDTO.builder()
                        .contentId(commentContentDO.getPrimaryKey().getContentId().toString())
                        .content(commentContentDO.getContent())
                        .build();
                r.add(f);
            });
        }
        return Response.success(r);
    }
}
