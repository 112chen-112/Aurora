//package com.quanxiaoha.xiaohashu.auth.filter;
//
//import com.alibaba.cloud.commons.lang.StringUtils;
//import com.quanxiaoha.framework.common.constants.GlobalConstants;
//import jakarta.servlet.FilterChain;
//import jakarta.servlet.ServletException;
//import jakarta.servlet.http.HttpServletRequest;
//import jakarta.servlet.http.HttpServletResponse;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.stereotype.Component;
//import org.springframework.web.filter.OncePerRequestFilter;
//
//import java.io.IOException;
//
//@Slf4j
//public class HeaderUserId2ContextFilter extends OncePerRequestFilter {
//
//    @Override
//    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
//                                    FilterChain filterChain) throws ServletException, IOException {
//
//        String userId = request.getHeader(GlobalConstants.USER_ID);
//
//        if(StringUtils.isBlank(userId))
//        {
//            filterChain.doFilter(request,response);
//            return;
//        }
//        log.info("## HeaderUserId2ContextFilter, 用户 ID: {}", userId);
//        try{
//            filterChain.doFilter(request,response);
//        }finally {
//            LoginUserContextHolder.delete();
//            log.info("===== 删除 ThreadLocal， userId: {}", userId);
//        }
//
//    }
//
//}
