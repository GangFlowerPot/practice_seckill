package com.dgq.seckill.common.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * RabbitMQ 配置类
 */
@Configuration
public class RabbitMQConfig {

    public static final String TEST_EXCHANGE = "seckill.test.exchange";

    public static final String TEST_QUEUE = "seckill.test.queue";

    public static final String TEST_ROUTING_KEY = "seckill.test.routing.key";

    public static final String SECKILL_EXCHANGE = "seckill.order.exchange";

    public static final String SECKILL_QUEUE = "seckill.order.queue";

    public static final String SECKILL_ROUTING_KEY = "seckill.order.create";

    public static final String SECKILL_DLX_EXCHANGE = "seckill.order.dlx.exchange";

    public static final String SECKILL_DLX_QUEUE = "seckill.order.dlx.queue";

    public static final String SECKILL_DLX_ROUTING_KEY = "seckill.order.dlx";

    /**
     * 自定义消息转换器，使用 Jackson 序列化（JSON 格式）
     * @return
     */
    @Bean
    public MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * 测试交换机（Direct 类型、持久化），仅在 dev 环境创建
     * @return
     */
    @Bean
    @Profile("dev")
    public DirectExchange testExchange() {
        // 参数：名称，是否持久化（durable）、是否自动删除（autoDelete）
        return new DirectExchange(TEST_EXCHANGE, true, false);
    }

    /**
     * 测试队列（持久化），仅在 dev 环境创建
     * @return
     */
    @Bean
    @Profile("dev")
    public Queue testQueue() {
        // 参数：名称、是否持久化
        return new Queue(TEST_QUEUE, true);
    }

    /**
     * 将测试队列绑定到测试交换机，指定路由键，仅在 dev 环境创建
     * @param testQueue
     * @param testExchange
     * @return
     */
    @Bean
    @Profile("dev")
    public Binding testBinding(Queue testQueue, DirectExchange testExchange) {
        return BindingBuilder.bind(testQueue)
            .to(testExchange)
            .with(TEST_ROUTING_KEY);
    }

    @Bean
    public DirectExchange seckillOrderExchange() {
        return new DirectExchange(SECKILL_EXCHANGE, true, false);
    }

    @Bean
    public Queue seckillOrderQueue () {
        return QueueBuilder.durable(SECKILL_QUEUE)
            .withArgument("x-dead-letter-exchange", SECKILL_DLX_EXCHANGE) // 死信交换机
            .withArgument("x-dead-letter-routing-key", SECKILL_DLX_ROUTING_KEY) // 死信交换机根据该路由键，把消息路由到死信队列
            .build();
    }

    @Bean
    public Binding seckillOrderBinding(Queue seckillOrderQueue, DirectExchange seckillOrderExchange) {
        return BindingBuilder.bind(seckillOrderQueue)
            .to(seckillOrderExchange)
            .with(SECKILL_ROUTING_KEY);
    }

    @Bean
    public DirectExchange seckillOrderDeadLetterExchange() {
        return new DirectExchange(SECKILL_DLX_EXCHANGE, true, false);
    }

    @Bean
    public Queue seckillOrderDeadLetterQueue() {
        return QueueBuilder.durable(SECKILL_DLX_QUEUE).build();
    }

    @Bean
    public Binding seckillOrderDeadLetterBinding(Queue seckillOrderDeadLetterQueue,
            DirectExchange seckillOrderDeadLetterExchange) {
        return BindingBuilder.bind(seckillOrderDeadLetterQueue)
                .to(seckillOrderDeadLetterExchange)
                .with(SECKILL_DLX_ROUTING_KEY);
    }
}
