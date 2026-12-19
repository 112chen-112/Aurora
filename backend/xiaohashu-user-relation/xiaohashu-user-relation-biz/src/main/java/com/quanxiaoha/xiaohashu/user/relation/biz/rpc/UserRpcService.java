package com.quanxiaoha.xiaohashu.user.relation.biz.rpc;


import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.user.api.UserFeignApi;
import com.quanxiaoha.xiaohashu.user.dto.req.FindUserByIdReqDTO;
import com.quanxiaoha.xiaohashu.user.dto.req.FindUserByIdsReqDTO;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByIdRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

@Component
public class UserRpcService {

    @Resource
    private UserFeignApi userFeignApi;

    public FindUserByIdRespDTO findUserById(Long userId)
    {
        FindUserByIdReqDTO findUserByIdReqDTO = FindUserByIdReqDTO.builder().id(userId).build();
        Response<FindUserByIdRespDTO> r = userFeignApi.findById(findUserByIdReqDTO);
        if(Objects.isNull(r)||!r.isSuccess())
        {
            return null;
        }
        return r.getData();
    }

    public List<FindUserByIdRespDTO> findUserByIds(List<Long> ids)
    {
        FindUserByIdsReqDTO findUserByIdReqDTO = FindUserByIdsReqDTO.builder().ids(ids).build();

        Response<List<FindUserByIdRespDTO>> r = userFeignApi.findByIds(findUserByIdReqDTO);
        if(Objects.isNull(r)||!r.isSuccess())
        {
            return null;
        }
        return r.getData();
    }
}
