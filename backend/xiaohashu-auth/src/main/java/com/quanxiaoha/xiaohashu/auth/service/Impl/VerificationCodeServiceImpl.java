package com.quanxiaoha.xiaohashu.auth.service.Impl;

import cn.hutool.core.util.RandomUtil;
import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.auth.constants.RedisKeyConstants;

import com.quanxiaoha.xiaohashu.auth.enums.ResponseCodeEnum;

import com.quanxiaoha.xiaohashu.auth.model.vo.verificationcode.SendVerificationCodeReqVO;
import com.quanxiaoha.xiaohashu.auth.service.VerificationCodeService;
import com.quanxiaoha.xiaohashu.auth.sms.AliyunSmsHelper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;


import java.util.concurrent.TimeUnit;


@Slf4j
@Service
public class VerificationCodeServiceImpl implements VerificationCodeService {

    @Resource
    private RedisTemplate<String,Object> redisTemplate;

    @Resource
    private ThreadPoolTaskExecutor taskExecutor;

    @Resource
    private AliyunSmsHelper aliyunSmsHelper;


    @Override
    public Response<?> send(SendVerificationCodeReqVO s) {

        String phone = s.getPhone();
        //构建key
        String key = RedisKeyConstants.buildVerificationCodeKey(phone);
        //判断目前redis内有没有未过期的验证码，有就拒绝返回
        if(redisTemplate.hasKey(key))
        {
            throw new BizException(ResponseCodeEnum.VERIFICATION_CODE_SEND_FREQUENTLY);
        }

        //没有的话就生成验证码并 TODO调用第三方的服务 生成验证码并写入redis
        String verificationCode = RandomUtil.randomNumbers(6);

        // 调用第三方短信发送服务
//        taskExecutor.submit(() -> {
//            String signName = "速通互联验证码"; // 签名，个人测试签名无法修改
//            String templateCode = "100001"; // 短信模板编码
//            // 短信模板参数，code 表示要发送的验证码；min 表示验证码有时间时长，即 3 分钟
//            String templateParam = String.format("{\"code\":\"%s\",\"min\":\"3\"}", verificationCode);
//            aliyunSmsHelper.sendMessage1(signName, templateCode, phone, templateParam);
//        });

        redisTemplate.opsForValue().set(key,verificationCode,3, TimeUnit.MINUTES);

        //写日志
        log.info("==> 手机号: {}, 已发送验证码：【{}】", phone, verificationCode);
        return Response.success();
    }



}
