package com.dgq.seckill.order.model.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 获取秒杀令牌
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class GetSeckillTokenRspVO {

    // 秒杀令牌
    private String token;

    // 过期时间
    private Long expireSeconds;

}
