package com.quanxiaoha.xiaohashu.oss.config;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.common.auth.CredentialsProviderFactory;
import com.aliyun.oss.common.auth.DefaultCredentialProvider;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

@Configuration
public class AliOSSConfig {

    @Resource
    private AliOssProperties aliOssProperties;

    @Lazy
    @Bean
    public OSS aliyunOSSClient() {
        // 设置访问凭证
        DefaultCredentialProvider credentialsProvider = CredentialsProviderFactory.newDefaultCredentialProvider(
                aliOssProperties.getAccessKey(), aliOssProperties.getSecretKey());

        // 创建 OSSClient 实例
        return new OSSClientBuilder().build(aliOssProperties.getEndpoint(), credentialsProvider);
    }
}
