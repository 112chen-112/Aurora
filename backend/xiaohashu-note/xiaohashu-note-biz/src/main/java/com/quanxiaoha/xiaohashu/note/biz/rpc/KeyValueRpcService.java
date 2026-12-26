package com.quanxiaoha.xiaohashu.note.biz.rpc;

import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.kv.api.KeyValueFeignApi;
import com.quanxiaoha.xiaohashu.kv.dto.req.AddNoteContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.DeleteNoteReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.req.FindNoteContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.resp.FindNoteContentRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.xiaohashu.note.biz.enums.ResponseCodeEnum;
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
        Response<FindNoteContentRespDTO> r;
        try {
            r = keyValueFeignApi.findNoteById(findNoteContentReqDTO);
        } catch (feign.FeignException ex) {
            throw new BizException(ResponseCodeEnum.CONTENT_UNAVAILABLE);
        }
        if (r != null && !r.isSuccess() && "KV-20000".equals(r.getErrorCode())) {
            throw new BizException(ResponseCodeEnum.CONTENT_MISSING);
        }
        if (r == null || !r.isSuccess() || r.getData() == null || r.getData().getContent() == null) {
            throw new BizException(ResponseCodeEnum.CONTENT_UNAVAILABLE);
        }
        return r.getData().getContent();
    }
}
