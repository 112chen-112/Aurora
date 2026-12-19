//package com.quanxiaoha.xiaohashu.auth.filter;
//
//import com.alibaba.ttl.TransmittableThreadLocal;
//import com.quanxiaoha.framework.common.constants.GlobalConstants;
//
//import java.util.HashMap;
//import java.util.Map;
//import java.util.Objects;
//
//public class LoginUserContextHolder {
//
//    private static final ThreadLocal<Map<String,Object>> LOGIN_USER_CONTEXT_THREAD_LOCAL
//            = TransmittableThreadLocal.withInitial(HashMap::new);
//
//    public static void setUserId(Long userId)
//    {
//        LOGIN_USER_CONTEXT_THREAD_LOCAL.get().put(GlobalConstants.USER_ID,userId);
//    }
//    public static Long getUserId()
//    {
//        Object value = LOGIN_USER_CONTEXT_THREAD_LOCAL.get().get(GlobalConstants.USER_ID);
//        if(Objects.isNull(value)) return null;
//        return Long.valueOf(value.toString());
//    }
//    public static void delete()
//    {
//        LOGIN_USER_CONTEXT_THREAD_LOCAL.remove();
//    }
//}
