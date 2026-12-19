package com.quanxiaoha.xiaohashu.note.biz.rpc;

import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.user.api.UserFeignApi;
import com.quanxiaoha.xiaohashu.user.dto.req.FindUserByIdReqDTO;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByIdRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
public class UserRPCService {

    @Resource
    private UserFeignApi userFeignApi;

    public FindUserByIdRespDTO findUserById(Long userId)
    {
        FindUserByIdReqDTO dto = FindUserByIdReqDTO.builder()
                .id(userId).build();
        Response<FindUserByIdRespDTO> r = userFeignApi.findById(dto);
        if(Objects.isNull(r)||!r.isSuccess())
        {
            return null;
        }
        return r.getData();
    }

}
