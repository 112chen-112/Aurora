package com.quanxiaoha.xiaohashu.user.biz.controller;


import com.quanxiaoha.framework.biz.operationlog.aspect.ApiOperationLog;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.user.biz.model.vo.UpdateUserInfoReqVO;
import com.quanxiaoha.xiaohashu.user.biz.service.UserService;
import com.quanxiaoha.xiaohashu.user.dto.req.*;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByIdRespDTO;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByPhoneRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/user")
@Slf4j
public class UserController {

    @Resource
    private UserService userService;

    @PostMapping(value = "/update",consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Response<?> updateUserInfo(@Validated @ModelAttribute UpdateUserInfoReqVO updateUserInfoReqVO)
    {
        return userService.updateUserInfo(updateUserInfoReqVO);
    }
    @PostMapping("/register")
    @ApiOperationLog(description = "用户注册")
    public Response<Long> register(@Validated @RequestBody RegisterUserReqDTO registerUserReqDTO)
    {
        return userService.register(registerUserReqDTO);
    }

    @PostMapping("/findByPhone")
    @ApiOperationLog(description = "手机号查询用户信息")
    public Response<FindUserByPhoneRespDTO> findByPhone(@RequestBody @Validated FindUserByPhoneReqDTO findUserByPhoneReqDTO)
    {
        return userService.findUserByPhone(findUserByPhoneReqDTO);
    }

    @PostMapping("/password/update")
    @ApiOperationLog(description = "修改用户密码")
    public Response<?> updatePassword(@RequestBody @Validated UpdateUserPasswordReqDTO dto)
    {
        return userService.updatePassword(dto);
    }

    @PostMapping("/findById")
    @ApiOperationLog(description = "根据用户id查找用户")
    public Response<FindUserByIdRespDTO> findUserById(@RequestBody @Validated FindUserByIdReqDTO findUserByIdReqDTO)
    {
        return userService.findUserById(findUserByIdReqDTO);
    }

    @PostMapping("/findByIds")
    @ApiOperationLog(description = "批量查询用户信息")
    public Response<List<FindUserByIdRespDTO>> findByIds(@Validated @RequestBody FindUserByIdsReqDTO findUserByIdsReqDTO) {
        return userService.findUserByIds(findUserByIdsReqDTO);
    }

}
