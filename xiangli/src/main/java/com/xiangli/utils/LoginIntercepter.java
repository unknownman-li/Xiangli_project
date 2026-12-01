package com.xiangli.utils;

import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

public class LoginIntercepter implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 0.跨域预检请求不带凭证，直接放行，交给 CORS 配置处理
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        // 1.判断ThreadLocal中是否有用户
        if (UserHolder.getUser() == null) {
            // 2.没有用户，拦截并返回401
            response.setStatus(401);
            return false;
        }
        // 3.有用户，放行
        return true;
    }
}
