package com.quanxiaoha.xiaohashu.oss.factory;


import com.quanxiaoha.xiaohashu.oss.strategy.FileStrategy;
import com.quanxiaoha.xiaohashu.oss.strategy.impl.AliOssFileStrategy;
import com.quanxiaoha.xiaohashu.oss.strategy.impl.MinioFileStrategy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Objects;

@RefreshScope
@Configuration
public class FileStrategyFactory {

    @Value("${storage.type}")
    private String strategyType;

    @RefreshScope
    @Bean
    public FileStrategy fileStrategy()
    {
        if(Objects.equals(strategyType,"aliyun"))
        {
            return new AliOssFileStrategy();
        }else if (Objects.equals(strategyType,"minio"))
        {
            return new MinioFileStrategy();
        }else {
            throw new IllegalArgumentException("不可用的存储类型");
        }
    }

}
