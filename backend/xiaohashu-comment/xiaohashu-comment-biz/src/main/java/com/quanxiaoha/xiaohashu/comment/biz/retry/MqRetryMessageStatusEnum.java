package com.quanxiaoha.xiaohashu.comment.biz.retry;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum MqRetryMessageStatusEnum {

    PENDING(0),
    SENDING(1),
    SUCCESS(2),
    DEAD(3);

    private final Integer code;
}
