package com.quanxiaoha.xiaohashu.auth.controller;


import com.quanxiaoha.framework.biz.operationlog.aspect.ApiOperationLog;
import com.quanxiaoha.framework.common.response.Response;

import com.quanxiaoha.xiaohashu.auth.model.vo.user.UpdatePasswordReqVO;
import com.quanxiaoha.xiaohashu.auth.model.vo.user.UserLoginReqVO;
import com.quanxiaoha.xiaohashu.auth.service.AuthService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping()
public class AuthController {


    @Resource
    private AuthService userService;


    @ApiOperationLog(description = "用户登录")
    @PostMapping("/login")
    public Response<String> loginAndRegister(@RequestBody @Validated UserLoginReqVO userLoginReqVO)
    {
        return userService.LoginAndRegister(userLoginReqVO);
    }

    @PostMapping("/logout")
    @ApiOperationLog(description = "账号登出")
    public Response<?> logout()
    {

        return userService.logout();
    }

    @PostMapping("/password/update")
    @ApiOperationLog(description = "密码修改")
    public Response<?> updatePW(@RequestBody @Validated UpdatePasswordReqVO vo)
    {
        return userService.updatePassword(vo);
    }

}
