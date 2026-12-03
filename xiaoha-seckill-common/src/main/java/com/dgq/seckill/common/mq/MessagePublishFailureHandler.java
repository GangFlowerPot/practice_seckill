package com.dgq.seckill.common.mq;

/**
 * 消息发布失败处理器
 */
public interface MessagePublishFailureHandler {

    // 发送消息时写入消息头，用于区分业务场景
    String MESSAGE_ID_HANDER = "x-message-id";

    // Broker 返回 Nack，表示 Broker 未能成功处理这条要发布的消息
    void handleConfirmNack(String messageId, String cause);

    // 消息到达交换机，但微路由到队列中
    void handleReturned(String messageId, String exchange, String routingKey);
}
