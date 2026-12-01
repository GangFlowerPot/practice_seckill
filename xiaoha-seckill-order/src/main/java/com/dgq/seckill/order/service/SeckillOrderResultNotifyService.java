package com.dgq.seckill.order.service;

import com.dgq.seckill.order.model.vo.FindSeckillOrderResultRspVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;;

/**
 * 秒杀订单结果通知
 */
public interface SeckillOrderResultNotifyService {

    // 订阅秒杀订单处理结果，用户建立 SSE 连接时调用
    SseEmitter subscribe(Long userId, String orderNo);

    // 推送秒杀订单处理结果，消费者处理完成后调用
    void notifyOrderResult(Long userId, FindSeckillOrderResultRspVO result);

}
