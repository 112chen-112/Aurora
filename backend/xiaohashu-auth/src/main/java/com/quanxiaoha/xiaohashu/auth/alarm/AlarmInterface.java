package com.quanxiaoha.xiaohashu.auth.alarm;

public interface AlarmInterface {


    /**
     * 发送警告消息
     * @param message
     * @return
     */
    boolean send(String message);
}
