package com.dgq.seckill.order.service;

/**
 * 秒杀验证码校验服务
 */
public interface SeckillCaptchaService {

    /**
     * 校验秒杀行为验证码
     *
     * @param captchaId 行为验证码二次校验 id
     */
    void verify(String captchaId);
}
