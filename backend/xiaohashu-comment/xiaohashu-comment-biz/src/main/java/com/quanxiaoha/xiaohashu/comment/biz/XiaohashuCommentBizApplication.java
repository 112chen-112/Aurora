package com.quanxiaoha.xiaohashu.comment.biz;


import com.quanxiaoha.xiaohashu.distributed.id.generator.api.DistributedIdGeneratorFeignApi;
import com.quanxiaoha.xiaohashu.kv.api.KeyValueFeignApi;
import com.quanxiaoha.xiaohashu.user.api.UserFeignApi;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.retry.annotation.EnableRetry;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableFeignClients(clients = { KeyValueFeignApi.class, DistributedIdGeneratorFeignApi.class, UserFeignApi.class })
@EnableRetry
@EnableScheduling
@SpringBootApplication
@MapperScan("com.quanxiaoha.xiaohashu.comment.biz.domain.mapper")
public class XiaohashuCommentBizApplication {

    public static void main(String[] args) {
        SpringApplication.run(XiaohashuCommentBizApplication.class, args);
    }

}
