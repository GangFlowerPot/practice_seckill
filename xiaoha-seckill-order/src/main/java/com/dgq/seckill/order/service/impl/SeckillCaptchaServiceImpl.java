package com.dgq.seckill.order.service.impl;

import org.springframework.stereotype.Service;

import com.dgq.seckill.common.enums.ResponseCodeEnum;
import com.dgq.seckill.common.exception.BizException;
import com.dgq.seckill.order.service.SeckillCaptchaService;

import cloud.tianai.captcha.application.ImageCaptchaApplication;
import cloud.tianai.captcha.spring.plugins.secondary.SecondaryVerificationApplication;
import cn.hutool.core.util.StrUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class SeckillCaptchaServiceImpl implements SeckillCaptchaService {

    @Resource
    private ImageCaptchaApplication imageCaptchaApplication;

    @Override
    public void verify(String captchaId) {
        // 行为验证码二次校验 id 不能为空
        if (StrUtil.isBlank(captchaId)) {
            throw new BizException(ResponseCodeEnum.PARAM_NOT_VALID);
        }

        // 二次校验
        boolean verified = false;
        if (imageCaptchaApplication instanceof SecondaryVerificationApplication secondaryVerificationApplication) {
            verified = secondaryVerificationApplication.secondaryVerification(captchaId);
        }

        // 如果校验失败，说明用户没有完成验证码，或者 captchaId 已过期 / 已停用
        if (!verified) {
            log.warn("==> 秒杀行为验证码校验失败，captchaId：{}", captchaId);
            throw new BizException(ResponseCodeEnum.CAPTCHA_VERIFICATION_FAILED);
        }
    }

}
