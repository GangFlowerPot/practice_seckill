package com.dgq.seckill.order.model.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SeckillOrderMqDTO {

    //下单用户id
    private Long userId;

    // 秒杀活动id
    private Long activityId;

    // 秒杀商品id
    private Long goodsId;

    // 商品名称快照
    private String goodsName;

    // 商品主图快照
    private String goodsImg;

    // 秒杀商品主键id
    private Long seckillGoodsId;

    //秒杀价格
    private BigDecimal seckillPrice;

    // 订单号
    private String orderNo;

    // 用户发起请求的时间（可用于追踪消息延迟）
    private LocalDateTime requestTime;

}
