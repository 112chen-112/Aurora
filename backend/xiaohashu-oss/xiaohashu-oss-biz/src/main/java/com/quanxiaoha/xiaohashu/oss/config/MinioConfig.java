package com.quanxiaoha.xiaohashu.oss.config;


import io.minio.MinioClient;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

@Configuration
public class MinioConfig {

    @Resource
    private MinioProperties minioProperties;

    @Lazy
    @Bean
    public MinioClient minioClient(MinioProperties minioProperties)
    {

        return MinioClient.builder().endpoint(minioProperties.getEndPoint())
                .credentials(minioProperties.getAccessKey(),minioProperties.getSecretKey())
                .build();
    }

}
