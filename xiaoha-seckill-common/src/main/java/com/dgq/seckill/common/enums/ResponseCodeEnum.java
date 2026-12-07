package com.dgq.seckill.common.enums;

import com.dgq.seckill.common.exception.BaseExceptionInterface;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ResponseCodeEnum implements BaseExceptionInterface {

    // ----------- 用户模块异常状态码 -----------
    SYSTEM_ERROR("10000", "出错啦，后台小哥正在努力修复中……"),
    PARAM_NOT_VALID("10001", "参数错误"),
    USER_MOBILE_EXISTS("20001", "该手机号已注册"),
    USER_VERIFY_CODE_ERROR("20002", "验证码错误"),
    USER_MOBILE_NOT_REGISTER("20003", "该手机号未注册"),
    USER_PASSWORD_ERROR("20004", "密码错误"),
    USER_STATUS_DISABLED("20005", "该账号已被禁用，请联系管理员"),
    VERIFY_CODE_TYPE_ERROR("20006", "验证码类型错误"),
    VERIFY_CODE_SEND_TOO_FREQUENT("20007", "验证码发送过于频繁，请稍后再试"),
    VERIFY_CODE_DAILY_LIMIT_EXCEEDED("20008", "验证码每日发送次数已达上限，请明天再试"),
    LOGIN_FAIL_TOO_MANY("20009", "密码错误次数过多，请 30 分钟后再试"),
    UNAUTHORIZED("20010", "未登录，请先登录"),
    USER_LOGIN_CREDENTIAL_ERROR("20011", "手机号或密码错误"),
    CAPTCHA_VERIFICATION_FAILED("20012", "行为验证码校验失败，请重新验证"),
    // ----------- 秒杀商品模块异常状态码 -----------
    SECKILL_ACTIVITY_NOT_EXIST("30001", "秒杀活动不存在"),
    SECKILL_GOODS_NOT_EXIST("30002", "秒杀商品不存在"),
    SECKILL_ACTIVITY_GOODS_EMPTY("30003", "该活动下暂无秒杀商品"),
    SECKILL_ACTIVITY_PREHEATING("30004", "活动缓存正在预热中，请稍后再试"),
    // ----------- 秒杀订单模块异常状态码 -----------
    SECKILL_ACTIVITY_NOT_STARTED("40001", "秒杀活动未开始"),
    SECKILL_ACTIVITY_ENDED("40002", "秒杀活动已结束"),
    SECKILL_GOODS_SOLD_OUT("40003", "商品已售罄"),
    SECKILL_ORDER_DUPLICATE("40004", "您已参与过此商品的秒杀"),
    SECKILL_ORDER_PROCESSING("40005", "您的订单正在处理中，请勿重复提交"),
    SECKILL_REQUEST_TOO_FREQUENT("40006", "请求过于频繁，请稍后再试"),
    SECKILL_TOKEN_INVALID("40007", "秒杀令牌无效，请刷新后重试"),
    SECKILL_TOKEN_GATE_EMPTY("40008", "本轮抢购资格已发放完"),
    SECKILL_SYSTEM_BUSY("40009", "当前抢购人数较多，请稍后再试"),
    ;

    private String errorCode;

    private String errorMessage;
}
