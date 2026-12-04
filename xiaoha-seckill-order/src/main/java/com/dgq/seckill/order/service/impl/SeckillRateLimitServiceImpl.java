package com.dgq.seckill.order.service.impl;

import java.util.List;
import java.util.Objects;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import com.dgq.seckill.order.service.SeckillRateLimitService;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class SeckillRateLimitServiceImpl implements SeckillRateLimitService{

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    // 秒杀接口限流 lua 脚本
    private final DefaultRedisScript<Long> seckillRateLimitScript;

    public SeckillRateLimitServiceImpl() {
        this.seckillRateLimitScript = new DefaultRedisScript<>();
        this.seckillRateLimitScript.setLocation(new ClassPathResource("lua/seckill_rate_limit.lua"));
        this.seckillRateLimitScript.setResultType(Long.class);
    }

    @Override
    public boolean tryAcquire(String limitKey, long maxCount, long windowSeconds) {
        // 执行限流 lua 脚本
        Long resultCode = stringRedisTemplate.execute(seckillRateLimitScript,
                List.of(limitKey), String.valueOf(maxCount), String.valueOf(windowSeconds));

        if (Objects.isNull(resultCode)) {
            throw new IllegalStateException("执行秒杀接口限流 lua 脚本失败");
        }

        // 是否允许
        boolean allowed = Objects.equals(resultCode, 1L);

        // 若不允许，记录日志
        if (!allowed) {
            log.warn("==> 秒杀接口触发限流，limitKey：{}，maxCount：{}，windowSeconds：{}",
                    limitKey, maxCount, windowSeconds);
        }
        return allowed;
    }

}
