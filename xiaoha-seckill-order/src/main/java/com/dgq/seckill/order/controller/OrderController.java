package com.dgq.seckill.order.controller;

import com.dgq.seckill.common.aspect.ApiOperationLog;
import com.dgq.seckill.common.utils.IpUtils;
import com.dgq.seckill.common.utils.Response;
import com.dgq.seckill.order.aspect.SeckillRateLimit;
import com.dgq.seckill.order.model.vo.*;
import com.dgq.seckill.order.service.OrderService;
import com.dgq.seckill.order.service.SeckillOrderResultNotifyService;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.http.MediaType;

@RestController
@RequestMapping("/seckill/order")
@Slf4j
public class OrderController {

    @Resource
    private OrderService orderService;

    @Resource
    private SeckillOrderResultNotifyService seckillOrderResultNotifyService;

    @PostMapping
    @ApiOperationLog(description = "秒杀下单")
    @SeckillRateLimit(userMaxCount = 5, userWindowSeconds = 10, ipMaxCount = 50, ipWindowSeconds = 10)
    public Response<DoSeckillRspVo> doSeckill(@RequestBody @Validated DoSeckillReqVo reqVo) {
        return orderService.doSeckill(reqVo);
    }

    @PostMapping("/result")
    @ApiOperationLog(description = "查询秒杀订单处理结果")
    public Response<FindSeckillOrderResultRspVO> findSeckillOrderResult(
            @RequestBody @Validated FindSeckillOrderResultReqVO reqVO) {
        return orderService.findSeckillOrderResult(reqVO);
    }

    @PostMapping(value = "/result/subscribe", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ApiOperationLog (description = "订阅秒杀订单处理结果")
    public SseEmitter subscribeSeckillOrderResult(@RequestBody @Validated SubscribeSeckillOrderResultReqVO reqVO) {
        // 获取当前登录用户id
        long userId = StpUtil.getLoginIdAsLong();
        return seckillOrderResultNotifyService.subscribe(userId, reqVO.getOrderNo());
    }

    @PostMapping("/token")
    @ApiOperationLog(description = "获取秒杀令牌")
    public Response<GetSeckillTokenRspVO> getSeckillToken(@RequestBody @Validated GetSeckillTokenReqVO reqVO) {
        return orderService.getSeckillToken(reqVO);
    }
}
