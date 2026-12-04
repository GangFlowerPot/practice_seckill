package com.dgq.seckill.common.utils;

import cn.hutool.core.util.StrUtil;
import jakarta.servlet.http.HttpServletRequest;

/**
 * IP 工具类
 */
public class IpUtils {

    // 代理服务器无法识别真实 IP 时，肯呢个会把请求头值设置为 unknown
    public static final String UNKNOWN = "unknown";

    public static String getClientIp(HttpServletRequest request) {
        // 真实生成环境中，请求通常会经过 NGINX、网关、负载均衡等代理层，
        // 这些代理层会把原始客户端 IP 放到下面这些请求头中
        String ip = getFirstNotBlankHeader(request,
                "X-Forwarded-for",
                "X-Real-IP",
                "Proxy-Client-IP",
                "WL-Proxy-Client-IP");

        // 如果没有经过代理，或者代理没有传递这些请求头，
        // 则回退 request.getRemoteAddr() 方法来获取
        if (StrUtil.isBlank(ip)) {
            ip= request.getRemoteAddr();
        }

        // X-Forwarded-For 可能是多个 IP，用逗号分隔，第一个通常是原始客户端 IP
        if (StrUtil.isNotBlank(ip) && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }

        return ip;
    }

    private static String getFirstNotBlankHeader(HttpServletRequest request, String... headerNames) {
        for (String headerName : headerNames) {
            String value = request.getHeader(headerName);
            if (StrUtil.isNotBlank(value) && !UNKNOWN.equalsIgnoreCase(value)) {
                return value;
            }
        }
        return null;
    }
}
