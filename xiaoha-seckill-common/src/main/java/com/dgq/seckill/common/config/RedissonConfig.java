package com.dgq.seckill.common.config;

import java.time.Duration;
import java.util.Objects;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;


/**
 * Redisson 配置类
 */
@Configuration
@EnableConfigurationProperties(RedisProperties.class)
public class RedissonConfig {

    @Bean
    public RedissonClient redissonClient(RedisProperties redisProperties) {
        // 创建 Redisson 配置对象
        Config config = new Config();

        // Redisson 单击模式地址，格式必须是 redis://loaclhost
        String address = "redis://" + redisProperties.getHost() + ":" + redisProperties.getPort();

        // 使用单击 Redis 配置，并复用 spring.data.redis 中的 database 配置
        SingleServerConfig singleServerConfig = config.useSingleServer()
            .setAddress(address)
            .setDatabase(redisProperties.getDatabase());

        // 如果 Redis 配置了密码，则同步设置到 Redisson 中
        if (StringUtils.hasText(redisProperties.getPassword())) {
            singleServerConfig.setPassword(redisProperties.getPassword());
        }

        // 复用 spring.data.redis.timeout 超时时间
        Duration timeout = redisProperties.getTimeout();
        if (Objects.nonNull(timeout)) {
            int timeoutMillis = Math.toIntExact(timeout.toMillis());
            singleServerConfig.setConnectTimeout(timeoutMillis);
            singleServerConfig.setTimeout(timeoutMillis);
        }

        // 根据配置创建 RedissonClient
        return Redisson.create(config);
    }
}
