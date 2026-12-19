package com.quanxiaoha.xiaohashu.auth.alarm;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class SmsAlarmHelper implements AlarmInterface{

    @Override
    public boolean send(String message) {

        log.info("==> 【短信警告】：{}",message);

        //


        return true;
    }
}
