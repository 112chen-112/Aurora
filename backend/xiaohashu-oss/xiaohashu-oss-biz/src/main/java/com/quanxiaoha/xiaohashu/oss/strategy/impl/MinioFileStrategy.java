package com.quanxiaoha.xiaohashu.oss.strategy.impl;

import com.quanxiaoha.xiaohashu.oss.config.MinioProperties;
import com.quanxiaoha.xiaohashu.oss.strategy.FileStrategy;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.errors.*;
import jakarta.annotation.Resource;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

@Slf4j

public class MinioFileStrategy implements FileStrategy {

    @Resource
    public MinioClient minioClient;
    @Resource
    public MinioProperties properties;

    @SneakyThrows
    @Override
    public String upLoadFile(MultipartFile file, String bucketName){

        log.info("## 文件上传至Minio OSS ...");
        //对文件判空
        if(file == null || file.getSize() == 0)
        {
            throw new RuntimeException("上传文件为空！");
        }

        //存储对象的名称和文件类型
        String on = file.getOriginalFilename();
        String contentType = file.getContentType();
        //获取文件后缀
        String suffix = on.substring(on.lastIndexOf("."));
        //拼接后缀，得到文件名
        String key = UUID.randomUUID().toString().replace("-","");
        String objectName = String.format("%s%s",key,suffix);
        //上传文件，得到访问链接
        minioClient.putObject(PutObjectArgs.builder()
                        .bucket(bucketName)
                        .object(objectName)
                        .stream(file.getInputStream(),file.getSize(),-1)
                        .contentType(contentType)
                .build());

        String url = String.format("%s/%s/%s",properties.getEndPoint(),bucketName,objectName);
        log.info("## 文件上传至Minio OSS 完成，访问路径：{}",url);
        return url;
    }
}
