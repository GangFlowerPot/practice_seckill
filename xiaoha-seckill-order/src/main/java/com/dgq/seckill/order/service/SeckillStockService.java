package com.dgq.seckill.order.service;

import com.dgq.seckill.order.enums.SeckillStockCompensationResultEnum;
import com.dgq.seckill.order.enums.SeckillStockDeductResultEnum;
import com.dgq.seckill.order.model.dto.SeckillOrderMqDTO;

/**
 * 秒杀库存服务
 */
public interface SeckillStockService {

    // redis lua 原子预扣库存
    SeckillStockDeductResultEnum proDeductStock(SeckillOrderMqDTO seckillOrderMqDTO, Long userOrderTtlSeconds,
                                               Long activityBeginTimeMillis, Long activityEndTimeMillis);

    SeckillStockCompensationResultEnum compensatePreDeductStock(Long activityId, Long goodsId,
                                                               Long userId, String orderNo);
}
