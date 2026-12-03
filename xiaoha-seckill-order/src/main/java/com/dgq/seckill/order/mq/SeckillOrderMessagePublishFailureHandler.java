package com.dgq.seckill.order.mq;

import org.springframework.stereotype.Component;

import com.dgq.seckill.common.mq.MessagePublishFailureHandler;
import com.dgq.seckill.order.service.SeckillOrderPreDeductCompensationService;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

/**
 * 秒杀订单消息发布失败处理器
 */
@Component
@Slf4j
public class SeckillOrderMessagePublishFailureHandler implements MessagePublishFailureHandler {

    @Resource
    private SeckillOrderPreDeductCompensationService seckillOrderPreDeductCompensationService;

    @Override
    public void handleConfirmNack(String messageId, String cause) {
        // 在这里实行 Redis 预扣回补
        seckillOrderPreDeductCompensationService.compensateWhenPublishFailed(messageId,
                "Confirm Nack: " + cause);
    }

    @Override
    public void handleReturned(String messageId, String exchange, String routingKey) {
        // 在这里执行 Redis 预扣回补
        seckillOrderPreDeductCompensationService.compensateWhenPublishFailed(messageId,
                "Return: exchange = " + exchange + ", routingKey = " + routingKey);
    }

}
