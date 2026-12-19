package com.quanxiaoha.xiaohashu.search.service.Impl;

import com.quanxiaoha.xiaohashu.search.service.ExtDictService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ExtDictServiceImpl implements ExtDictService {

    @Value("${elasticsearch.hotUpdateExtDict}")
    private String hotUpdateExtDict;

    @Override
    public ResponseEntity<String> getHotUpdateExtDict() {

        try {

            Path path = Paths.get(hotUpdateExtDict);
            long lastModifiedTime = Files.getLastModifiedTime(path).toMillis();

            //设置eTag
            String fileContent = Files.lines(path).collect(Collectors.joining("\n"));
            String eTag = String.valueOf(fileContent.hashCode());

            HttpHeaders headers = new HttpHeaders();
            headers.set("ETag",eTag);

            headers.setContentType(MediaType.valueOf("text/plain;charset=UTF-8"));
            return ResponseEntity.ok().headers(headers).lastModified(lastModifiedTime).body(fileContent);


        }catch (Exception e)
        {
            log.error("==> 获取热更新词典异常: ", e);
        }

        return null;
    }
}
