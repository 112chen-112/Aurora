package com.quanxiaoha.xiaohashu.gateway.auth;


import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import cn.dev33.satoken.reactor.filter.SaReactorFilter;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
public class SaTokenConfig {

    public static final String VERIFIED_USER = SaTokenConfig.class.getName() + ".userId";

    @Bean
    public SaReactorFilter saReactorFilter()
    {
        return new SaReactorFilter()
                .addInclude("/**")
                .addExclude()
                .setAuth(obj->{
                    SaRouter.match("/**")
                            .notMatch("/auth/login")
                            .notMatch("/auth/verification/code/send")
                            .notMatch("/note/channel/list", "/note/topic/list", "/note/discover/note/list",
                                    "/note/note/detail", "/note/note/isLikedAndCollectedData",
                                    "/comment/comment/list", "/comment/comment/child/list",
                                    "/user/user/profile", "/note/profile/note/list", "/search/search/note")
                            .check(r -> StpUtil.checkLogin());
                    // 认证回调中可以使用 Sa-Token 上下文，后续响应式过滤器从本次请求读取身份。
                    Object userId = StpUtil.getLoginIdDefaultNull();
                    if (userId != null) SaHolder.getStorage().set(VERIFIED_USER, userId.toString());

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
