package com.quanxiaoha.xiaohahsu.kv.biz.service;


import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.kv.dto.req.AddNoteContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.DeleteNoteReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.FindNoteContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.resp.FindNoteContentRespDTO;

public interface NoteContentService {


    Response<?> addNoteContent(AddNoteContentReqDTO addNoteContentReqDTO);
    Response<FindNoteContentRespDTO> findNoteContent(FindNoteContentReqDTO findNoteContentReqDTO);
    Response<?> deleteNoteById(DeleteNoteReqDTO deleteNoteReqDTO);


}
