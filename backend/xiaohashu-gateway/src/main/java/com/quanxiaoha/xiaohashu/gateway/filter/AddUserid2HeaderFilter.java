package com.quanxiaoha.xiaohashu.gateway.filter;

import cn.dev33.satoken.stp.StpUtil;
import com.quanxiaoha.framework.common.constants.GlobalConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import org.springframework.http.HttpCookie;
import java.util.Optional;


@Slf4j
@Component
public class AddUserid2HeaderFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {


        log.info("==========>AddUserid2HeaderFilter");

//        String cookieToken = Optional.ofNullable(exchange.getRequest().getCookies().getFirst("satoken"))
//                .map(HttpCookie::getValue).orElse(null);
//        log.info("==========>AddUserid2HeaderFilter cookieToken={}", cookieToken);
//
//        log.info("==========>AddUserid2HeaderFilter stpToken={}", StpUtil.getTokenValue());
//        log.info("==========>AddUserid2HeaderFilter token={}", StpUtil.getTokenValue());
//        log.info("==========>AddUserid2HeaderFilter isLogin={}", StpUtil.isLogin());
//        log.info("==========>AddUserId2HeaderFilter: method={}, path={}",
//                exchange.getRequest().getMethod(), exchange.getRequest().getPath());
//        log.info("==========>AddUserid2HeaderFilter isLogin={}", StpUtil.isLogin());
        Long userId = null;
        try {
            userId = StpUtil.getLoginIdAsLong();
        }catch (Exception e)
        {
            return chain.filter(exchange);
        }
        log.info("==========>AddUserid2HeaderFilter 当前登录用户Id：{}",userId);

        Long finalUserId = userId;
        ServerWebExchange newExchange = exchange.mutate().request(builder -> {
           builder.header(GlobalConstants.USER_ID,String.valueOf(finalUserId));
        }).build();

        return chain.filter(newExchange);
    }

    @Override
    public int getOrder() {
        return -98;
    }
}
