package com.quanxiaoha.xiaohashu.search;

import org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@Import(RocketMQAutoConfiguration.class)
@EnableScheduling
@SpringBootApplication
public class XiaohashuSearchApplication {

    public static void main(String[] args) {
        SpringApplication.run(XiaohashuSearchApplication.class, args);
    }

}