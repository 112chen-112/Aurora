package com.quanxiaoha.xiaohashu.auth.service.Impl;

import cn.dev33.satoken.stp.SaTokenInfo;
import cn.dev33.satoken.stp.StpUtil;
import com.google.common.base.Preconditions;
import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.auth.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.auth.enums.LoginTypeEnum;
import com.quanxiaoha.xiaohashu.auth.enums.ResponseCodeEnum;
import com.quanxiaoha.xiaohashu.auth.model.vo.user.UpdatePasswordReqVO;
import com.quanxiaoha.xiaohashu.auth.model.vo.user.UserLoginReqVO;
import com.quanxiaoha.xiaohashu.auth.rpc.UserRpcService;
import com.quanxiaoha.xiaohashu.auth.service.AuthService;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByPhoneRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;


@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    @Resource
    private RedisTemplate<String,Object> redisTemplate;

    @Resource
    private PasswordEncoder passwordEncoder;

    @Resource
    private UserRpcService userRpcService;

    @Transactional(rollbackFor = Exception.class)
    @Override
    public Response<String> LoginAndRegister(UserLoginReqVO vo) {
        String phone = vo.getPhone();
        String code = vo.getCode();
        Long userId = null;
        LoginTypeEnum loginTypeEnum = LoginTypeEnum.valueOf(vo.getType());
        if(Objects.isNull(loginTypeEnum))
        {
            //登录type不对抛异常
            throw new BizException(ResponseCodeEnum.LOGIN_TYPE_ERROR);
        }
        switch (loginTypeEnum){
            case VERIFICATION_CODE : {
                Preconditions.checkArgument(StringUtils.isNoneBlank(code), "验证码不能为空！");
                String key = RedisKeyConstants.buildVerificationCodeKey(phone);
                String sendCode = (String) redisTemplate.opsForValue().get(key);
                if (!Objects.equals(sendCode, code)) {
                    return Response.fail(ResponseCodeEnum.VERIFICATION_CODE_ERROR);
                }

                userId = userRpcService.registerUser(phone);
                if(Objects.isNull(userId))
                {
                    throw new BizException(ResponseCodeEnum.LOGIN_FAIL);
                }
                break;
            }


            case PASSWORD: {
                String password = vo.getPassword();
                if(StringUtils.isBlank(password))
                {
                    return Response.fail(ResponseCodeEnum.PARAM_NOT_VALID.getErrorCode(),"密码不能为空！");
                }
                FindUserByPhoneRespDTO respDTO = userRpcService.findByPhone(phone);
                if(Objects.isNull(respDTO))
                {
                    throw new BizException(ResponseCodeEnum.USER_NOT_FOUND);
                }



                boolean isPswCorrect = passwordEncoder.matches(password,respDTO.getPassword());
                if(!isPswCorrect)
                {
                    throw new BizException(ResponseCodeEnum.PHONE_OR_PASSWORD_ERROR);
                }
                userId = respDTO.getId();
                break;
            }
            default:
            {
                throw new BizException(ResponseCodeEnum.LOGIN_TYPE_ERROR);
            }

        }

        StpUtil.login(userId);
        SaTokenInfo saTokenInfo = StpUtil.getTokenInfo();
        return Response.success(saTokenInfo.tokenValue);
    }


    @Override
    public Response<?> logout() {

        //网关已经做到拦截无token对的调用，所以需要在satoken里吧用户踢下线就好了
        Long userId = LoginUserContextHolder.getUserId();
        if(Objects.isNull(userId))
        {
            log.error("ThreadLocal 中无 userId");
            throw new RuntimeException();
        }
        StpUtil.logout(userId);
        return Response.success();
    }

    @Override
    public Response<?> updatePassword(UpdatePasswordReqVO updatePasswordReqVO) {

        Long userId = LoginUserContextHolder.getUserId();
        String newPassword = updatePasswordReqVO.getNewPassword();
        String ep = passwordEncoder.encode(newPassword);

        userRpcService.updatePassword(ep);
        return Response.success();
    }
}
