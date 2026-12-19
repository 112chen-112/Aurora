package com.quanxiaoha.xiaohashu.user.biz.rpc;

import com.quanxiaoha.xiaohashu.distributed.id.generator.api.DistributedIdGeneratorFeignApi;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

@Component
public class DistributedIdGeneratorRPCService {

    @Resource
    private DistributedIdGeneratorFeignApi idFeignApi;

    private static final String BIZ_TAG_XIAOHASHU_ID = "leaf-segment-xiaohashu-id";
    private static final String BIZ_TAG_USER_ID = "leaf-segment-user-id";
    private String generateSegmentId(String key)
    {
        return idFeignApi.getSegmentId(key);
    }
    private String generateSnowflakeId(String key)
    {
        return idFeignApi.getSnowflakeId(key);
    }
    public String generateXiaohashuId()
    {
        return this.generateSegmentId(BIZ_TAG_XIAOHASHU_ID);
    }
    public String generateUserId()
    {
        return this.generateSegmentId(BIZ_TAG_USER_ID);
    }
}
