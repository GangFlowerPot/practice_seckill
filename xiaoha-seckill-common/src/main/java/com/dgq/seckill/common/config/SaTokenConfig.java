package com.dgq.seckill.common.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 注册 SaToken 拦截器，打开注解式鉴权功能
        registry.addInterceptor(new SaInterceptor(handle -> {
            // 秒杀下单接口，需要登录
            SaRouter.match("/seckill/order", r -> StpUtil.checkLogin());
            // 登出接口，需要登录
            SaRouter.match("/user/logout", r -> StpUtil.checkLogin());
            // 管理端接口，需要登录
            SaRouter.match("/admin/**", r -> StpUtil.checkLogin());
        })).addPathPatterns("/**")
                .excludePathPatterns("/seckill/order/result/subscribe");
    }
}
