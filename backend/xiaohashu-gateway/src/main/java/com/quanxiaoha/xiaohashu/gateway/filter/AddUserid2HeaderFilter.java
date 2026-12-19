package com.quanxiaoha.xiaohashu.gateway.filter;

import com.quanxiaoha.xiaohashu.gateway.auth.SaTokenConfig;
import com.quanxiaoha.framework.common.constants.GlobalConstants;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;


@Component
public class AddUserid2HeaderFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        // 只信任网关识别到的登录身份。公开路由也必须移除客户端传入的用户编号。
        String id = exchange.getAttribute(SaTokenConfig.VERIFIED_USER);
        return chain.filter(exchange.mutate().request(builder -> builder.headers(headers -> {
            headers.remove(GlobalConstants.USER_ID);
            if (id != null) headers.set(GlobalConstants.USER_ID, id);
        })).build());
    }

    @Override
    public int getOrder() {
        return -98;
    }
}
