package com.dgq.seckill.order.consumer;


import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.dgq.seckill.order.model.dto.SeckillOrderMqDTO;
import com.dgq.seckill.order.service.OrderService;
import com.rabbitmq.client.Channel;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

import com.dgq.seckill.common.config.RabbitMQConfig;

@Component
@Slf4j
public class SeckillOrderConsumer {

    @Resource
    private OrderService orderService;

    @RabbitListener(queues = RabbitMQConfig.SECKILL_QUEUE, concurrency = "5-10")
    public void consume(SeckillOrderMqDTO seckillOrderMqDTO, Channel channel, Message message) throws Exception{
        // deliveryTag 是 RabbitMQ 给当前投递消息分配的唯一编号，手动 ACK/NACK 时必须带上它
        long deliveryTag = message.getMessageProperties().getDeliveryTag();

        log.info("## 收到秒杀订单消息：{}", seckillOrderMqDTO);

        try {
            orderService.createSeckillOrder(seckillOrderMqDTO);
        } catch (Exception e) {
            log.info("## 秒杀订单消息处理出现系统异常，进入死信队列，orderNo：{}，deliveryTag：{}",
                    seckillOrderMqDTO.getOrderNo(), deliveryTag);

            // requeue=false：不重新入主队列，交给死信队列兜底，避免异常消息无限重试
            // 系统异常 -> 不重回主队列 -> 进入死信队列 -> 后续告警/人工补偿
            channel.basicNack(deliveryTag, false, false);
            return ;
        }

        // 手动 ACK，RabbitMQ 才会将该消息从队列中删除
        channel.basicAck(deliveryTag, false);
        log.info("==> 秒杀订单消息已 ACK，orderNo：{}，deliveryTag：{}",
                seckillOrderMqDTO.getOrderNo(), deliveryTag);
    }

}
