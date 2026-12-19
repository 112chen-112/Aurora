package com.quanxiaoha.xiaohashu.auth.rpc;


import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.user.api.UserFeignApi;
import com.quanxiaoha.xiaohashu.user.dto.req.FindUserByPhoneReqDTO;
import com.quanxiaoha.xiaohashu.user.dto.req.RegisterUserReqDTO;
import com.quanxiaoha.xiaohashu.user.dto.req.UpdateUserPasswordReqDTO;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByPhoneRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

@Component
public class UserRpcService {

    @Resource
    private UserFeignApi userFeignApi;

    public Long registerUser(String phone)
    {
        RegisterUserReqDTO registerUserReqDTO = new RegisterUserReqDTO();
        registerUserReqDTO.setPhone(phone);
        Response<Long> r = userFeignApi.register(registerUserReqDTO);
        if(!r.isSuccess())
        {
            return null;
        }
        return r.getData();
    }

    public FindUserByPhoneRespDTO findByPhone(String p)
    {
        FindUserByPhoneReqDTO dto = FindUserByPhoneReqDTO.builder().phone(p).build();
        Response<FindUserByPhoneRespDTO> r = userFeignApi.findByPhone(dto);
        if(!r.isSuccess())
        {
            return null;
        }
        return r.getData();
    }
    public void updatePassword(String encodePassword)
    {
        UpdateUserPasswordReqDTO dto = UpdateUserPasswordReqDTO.builder().encodePassword(encodePassword)
                .build();
        userFeignApi.updatePassword(dto);
    }
}
