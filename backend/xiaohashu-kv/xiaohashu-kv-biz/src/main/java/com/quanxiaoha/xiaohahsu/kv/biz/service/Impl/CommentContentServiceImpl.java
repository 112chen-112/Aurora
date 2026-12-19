package com.quanxiaoha.xiaohahsu.kv.biz.service.Impl;

import com.quanxiaoha.xiaohashu.kv.dto.req.DeleteCommentContentReqDTO;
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
import java.util.stream.Collectors;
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

        // Cassandra 的分区键是 (note_id, year_month)。每次只读取一个分区的 UUID。
        var byMonth = commentContentKeys.stream().collect(Collectors.groupingBy(FindCommentContentReqDTO::getYearMonth));
        List<CommentContentDO> commentContentDOS = Lists.newArrayList();
        byMonth.forEach((month, keys) -> {
            var ids = keys.stream().map(k -> UUID.fromString(k.getContentId())).distinct().toList();
            commentContentDOS.addAll(commentContentRepository
                    .findByPrimaryKeyNoteIdAndPrimaryKeyYearMonthAndPrimaryKeyContentIdIn(noteId, month, ids));
        });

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

    @Override
    public Response<?> deleteCommentContent(DeleteCommentContentReqDTO request) {
        var key = CommentContentPrimaryKey.builder()
                .noteId(request.noteId())
                .yearMonth(request.yearMonth())
                .contentId(UUID.fromString(request.contentId()))
                .build();
        commentContentRepository.deleteById(key);
        return Response.success();
    }
}
