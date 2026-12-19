package com.quanxiaoha.xiaohashu.oss.config;


import lombok.Data;
import lombok.Getter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "storage.aliyun-oss")
@Data
@Getter
public class AliOssProperties {
    private String endpoint;
    private String accessKey;
    private String secretKey;
}
