package com.quanxiaoha.xiaohashu.auth.service;


import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.auth.model.vo.user.UpdatePasswordReqVO;
import com.quanxiaoha.xiaohashu.auth.model.vo.user.UserLoginReqVO;


public interface AuthService {

    /**
     * 登录和注册业务
     * @param vo
     * @return
     */
    Response<String> LoginAndRegister(UserLoginReqVO vo);

    Response<?> logout();

    Response<?> updatePassword(UpdatePasswordReqVO updatePasswordReqVO);
}
