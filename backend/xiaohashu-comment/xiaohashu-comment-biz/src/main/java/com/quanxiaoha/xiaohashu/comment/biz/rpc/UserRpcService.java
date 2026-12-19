package com.quanxiaoha.xiaohashu.comment.biz.rpc;

import cn.hutool.core.collection.CollUtil;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.user.api.UserFeignApi;
import com.quanxiaoha.xiaohashu.user.dto.req.FindUserByIdsReqDTO;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByIdRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

@Component
@Slf4j
public class UserRpcService {

    @Resource
    private UserFeignApi userFeignApi;

    public List<FindUserByIdRespDTO> findUserByIds(List<Long> userIds)
    {
        if(CollUtil.isEmpty(userIds))
        {
            return null;
        }

        FindUserByIdsReqDTO dto = FindUserByIdsReqDTO.builder().ids(userIds.stream().distinct().toList()).build();
        Response<List<FindUserByIdRespDTO>> response = userFeignApi.findByIds(dto);
        if(Objects.isNull(response)|| !response.isSuccess())
        {
            return null;
        }
        return response.getData();
    }
}
