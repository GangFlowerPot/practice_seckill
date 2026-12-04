package com.dgq.seckill.order.service;

/**
 * 秒杀接口限流
 */
public interface SeckillRateLimitService {

    // 尝试获取一次请求资格
    boolean tryAcquire(String limitKey, long maxCount, long windowSeconds);
}
