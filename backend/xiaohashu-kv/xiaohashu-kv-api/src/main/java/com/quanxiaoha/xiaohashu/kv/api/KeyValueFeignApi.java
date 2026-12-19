package com.quanxiaoha.xiaohashu.kv.api;

import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.kv.constants.ApiConstants;
import com.quanxiaoha.xiaohashu.kv.dto.req.*;
import com.quanxiaoha.xiaohashu.kv.dto.resp.FindCommentContentRspDTO;
import com.quanxiaoha.xiaohashu.kv.dto.resp.FindNoteContentRespDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;


@FeignClient(name = ApiConstants.SERVICE_NAME)
public interface KeyValueFeignApi {

    String prefix = "/kv";

    @PostMapping(value = prefix + "/note/content/add")
    Response<?> addNoteContent(@RequestBody AddNoteContentReqDTO addNoteContentReqDTO);

    @PostMapping(value = prefix + "/note/content/find")
    Response<FindNoteContentRespDTO> findNoteById(@RequestBody FindNoteContentReqDTO findNoteContentReqDTO);

    @PostMapping(value = prefix + "/note/content/delete")
    Response<?> deleteNoteById(@RequestBody DeleteNoteReqDTO deleteNoteReqDTO);

    @PostMapping(value = prefix + "/comment/content/batchAdd")
    Response<?> batchAddCommentContent(@RequestBody BatchAddCommentContentReqDTO batchAddCommentContentReqDTO);

    @PostMapping(value = prefix + "/comment/content/batchFind")
    Response<List<FindCommentContentRspDTO>> batchFindCommentContent(@RequestBody BatchFindCommentContentReqDTO batchFindCommentContentReqDTO);

    @PostMapping(value = prefix + "/comment/content/delete")
    Response<?> deleteCommentContent(@RequestBody DeleteCommentContentReqDTO request);
}
