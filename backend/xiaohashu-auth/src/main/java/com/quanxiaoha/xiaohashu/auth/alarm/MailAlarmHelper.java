package com.quanxiaoha.xiaohashu.auth.alarm;


import lombok.extern.slf4j.Slf4j;

@Slf4j
public class MailAlarmHelper implements AlarmInterface{

    @Override
    public boolean send(String message) {

        log.info("==> 【发送邮件】：{}",message);

        //


        return true;
    }
}
