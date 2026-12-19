package com.quanxiaoha.xiaohashu.gateway.auth;


import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import cn.dev33.satoken.reactor.filter.SaReactorFilter;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
public class SaTokenConfig {

    @Bean
    public SaReactorFilter saReactorFilter()
    {
        return new SaReactorFilter()
                .addInclude("/**")
                .addExclude()
                .setAuth(obj->{
                    log.info("==================> SaReactorFilter Path: {}", SaHolder.getRequest().getRequestPath());
                    log.info("==================> SaReactorFilter token={}", StpUtil.getTokenValue());
                    log.info("==================> SaReactorFilter isLogin={}", StpUtil.isLogin());
                    SaRouter.match("/**")
                            .notMatch("/auth/login")
                            .notMatch("/auth/verification/code/send")
                            .check(r->StpUtil.checkLogin());
                    SaRouter.match("/auth/logout", r -> StpUtil.checkPermission("app:note:publish"));
                })
                .setError(e->{
                    if(e instanceof NotLoginException)
                    {
                        throw new NotLoginException(e.getMessage(),null,null);
                    }else if(e instanceof NotPermissionException||e instanceof NotRoleException)
                    {
                        throw new NotPermissionException(e.getMessage());

                    }else {
                        throw new RuntimeException();
                    }

                });
    }


}
