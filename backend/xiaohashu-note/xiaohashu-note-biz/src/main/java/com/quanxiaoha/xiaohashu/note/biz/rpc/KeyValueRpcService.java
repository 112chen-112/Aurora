package com.quanxiaoha.xiaohashu.note.biz.rpc;

import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.kv.api.KeyValueFeignApi;
import com.quanxiaoha.xiaohashu.kv.dto.req.AddNoteContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.DeleteNoteReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.FindNoteContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.resp.FindNoteContentRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
public class KeyValueRpcService {

    @Resource
    private KeyValueFeignApi keyValueFeignApi;

    public boolean saveNoteContent(String uuid,String content)
    {
        AddNoteContentReqDTO dto = AddNoteContentReqDTO
                .builder()
                .uuid(uuid)
                .content(content)
                .build();

        Response<?> response =  keyValueFeignApi.addNoteContent(dto);
        return Objects.nonNull(response) && response.isSuccess();
    }

    public boolean deleteNoteContent(String uuid)
    {
        DeleteNoteReqDTO deleteNoteReqDTO = DeleteNoteReqDTO.builder()
                .uuid(uuid)
                .build();
        Response<?> response =  keyValueFeignApi.deleteNoteById(deleteNoteReqDTO);
        return Objects.nonNull(response) && response.isSuccess();
    }

    public String findNoteContent(String uuid)
    {
        FindNoteContentReqDTO findNoteContentReqDTO = FindNoteContentReqDTO.builder().uuid(uuid).build();
        Response<FindNoteContentRespDTO> r = keyValueFeignApi.findNoteById(findNoteContentReqDTO);
        if(Objects.isNull(r)||!r.isSuccess()||Objects.isNull(r.getData()))
        {
            return null;
        }
        return r.getData().getContent();
    }
}
