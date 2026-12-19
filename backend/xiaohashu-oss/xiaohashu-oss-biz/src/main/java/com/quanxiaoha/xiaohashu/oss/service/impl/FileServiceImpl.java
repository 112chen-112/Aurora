package com.quanxiaoha.xiaohashu.oss.service.impl;

import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.oss.service.FileService;
import com.quanxiaoha.xiaohashu.oss.strategy.FileStrategy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
public class FileServiceImpl implements FileService {

    @Resource
    public FileStrategy fileStrategy;

    private static final String BUCKET_NAME = "xiaohashu-calvin";

    @Override
    public Response<?> uploadFile(MultipartFile file) {

        return Response.success(fileStrategy.upLoadFile(file,BUCKET_NAME));
    }
}
