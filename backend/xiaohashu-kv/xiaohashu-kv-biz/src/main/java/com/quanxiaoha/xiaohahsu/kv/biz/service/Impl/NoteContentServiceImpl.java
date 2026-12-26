package com.quanxiaoha.xiaohahsu.kv.biz.service.Impl;

import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohahsu.kv.biz.domain.dataobject.NoteContentDO;
import com.quanxiaoha.xiaohahsu.kv.biz.repository.NoteContentRepository;
import com.quanxiaoha.xiaohahsu.kv.biz.service.NoteContentService;
import com.quanxiaoha.xiaohashu.kv.dto.req.AddNoteContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.DeleteNoteReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.FindNoteContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.resp.FindNoteContentRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import com.quanxiaoha.xiaohahsu.kv.biz.enums.ResponseCodeEnum;
import java.util.Optional;
import java.util.UUID;

@Service
public class NoteContentServiceImpl implements NoteContentService {

    @Resource
    private NoteContentRepository noteContentRepository;


    @Override
    public Response<?> addNoteContent(AddNoteContentReqDTO addNoteContentReqDTO) {

        String uuid = addNoteContentReqDTO.getUuid();
        String content = addNoteContentReqDTO.getContent();
        NoteContentDO noteContentDO = NoteContentDO.builder()
                        .id(UUID.fromString(uuid)).content(content).build();//todo 暂时用随机id

        noteContentRepository.save(noteContentDO);
        return Response.success();
    }

    @Override
    public Response<FindNoteContentRespDTO> findNoteContent(FindNoteContentReqDTO findNoteContentReqDTO)
    {
        String uuid = findNoteContentReqDTO.getUuid();

        Optional<NoteContentDO> optional = noteContentRepository.findById(UUID.fromString(uuid));
        if (optional.isEmpty()) return Response.fail(ResponseCodeEnum.NOTE_CONTENT_NOT_FOUND);
        NoteContentDO contentDO = optional.get();
        FindNoteContentRespDTO r = FindNoteContentRespDTO.builder()
                .content(contentDO.getContent())
                .uuid(contentDO.getId())
                .build();


        return Response.success(r);
    }

    @Override
    public Response<?> deleteNoteById(DeleteNoteReqDTO deleteNoteReqDTO) {

        String uuid = deleteNoteReqDTO.getUuid();

        noteContentRepository.deleteById(UUID.fromString(uuid));

        return Response.success();
    }
}
