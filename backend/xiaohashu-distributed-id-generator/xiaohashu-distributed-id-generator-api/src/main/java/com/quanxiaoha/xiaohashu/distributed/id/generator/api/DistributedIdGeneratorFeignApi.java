package com.quanxiaoha.xiaohashu.distributed.id.generator.api;

import com.quanxiaoha.xiaohashu.distributed.id.generator.constants.ApiConstants;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = ApiConstants.SERVICE_NAME)
public interface DistributedIdGeneratorFeignApi {

    final String FREFIX = "/id";

    @GetMapping(value = FREFIX+"/segment/get/{key}")
    public String getSegmentId(@PathVariable("key") String key);

    @GetMapping(value = FREFIX+"/snowflake/get/{key}")
    public String getSnowflakeId(@PathVariable("key") String key);
}
