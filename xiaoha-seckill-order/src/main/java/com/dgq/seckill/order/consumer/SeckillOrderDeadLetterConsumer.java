package com.dgq.seckill.order.consumer;

import java.io.IOException;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

import com.dgq.seckill.common.config.RabbitMQConfig;
import com.dgq.seckill.order.model.dto.SeckillOrderMqDTO;
import com.rabbitmq.client.Channel;

/**
 * 秒杀订单死信消费者
 */
@Component
@Slf4j
public class SeckillOrderDeadLetterConsumer {

    @RabbitListener(queues = RabbitMQConfig.SECKILL_DLX_QUEUE)
    public void consume(SeckillOrderMqDTO seckillOrderMqDTO, Channel channel, Message message) throws IOException{
        log.error("## 收到秒杀订单死信消息，orderNo：{}，activityId：{}，goodsId：{}",
                 seckillOrderMqDTO.getOrderNo(), seckillOrderMqDTO.getActivityId(), seckillOrderMqDTO.getGoodsId());

        // deliveryTag 是 RabbitMQ 给当前投递消息分配的唯一编号，手动 ACK/NACK 时必须带上它
        long deliveryTag = message.getMessageProperties().getDeliveryTag();

        // 死信消息处理完成后，主动 ACK，否则项目重启，这条死信还会被再次投递
        channel.basicAck(deliveryTag, false);

        log.info("## 秒杀订单死信消息已 ACK，orderNo：{}，deliveryTag：{}",
                 seckillOrderMqDTO.getOrderNo(), deliveryTag);
    }
}
