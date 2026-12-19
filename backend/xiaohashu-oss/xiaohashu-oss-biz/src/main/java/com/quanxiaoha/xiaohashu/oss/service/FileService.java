package com.quanxiaoha.xiaohashu.oss.service;

import com.quanxiaoha.framework.common.response.Response;
import org.springframework.web.multipart.MultipartFile;

public interface FileService {

    Response<?> uploadFile(MultipartFile file);
}
