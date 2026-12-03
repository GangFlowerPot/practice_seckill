package com.dgq.seckill.order.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 秒杀库存预扣结果
 */
@Getter
@AllArgsConstructor
public enum SeckillStockDeductResultEnum {

    ACTIVITY_ENDED(4L, "秒杀活动已结束"),
    ACTIVITY_NOT_STARTED(3L, "秒杀活动未开始"),
    SUCCESS(1L, "库存预扣成功"),
    SOLD_OUT(0L, "秒杀商品已售罄"),
    STOCK_NOT_PREHEATED(-1L, "秒杀库存未预热"),
    REPEATED_ORDER(2L, "请勿重复参与秒杀"),
    ;

    private final Long code;

    private final String description;

    public static SeckillStockDeductResultEnum getByCode(Long code) {
        for (SeckillStockDeductResultEnum value : values()) {
            if (value.getCode().equals(code)) {
                return value;
            }
        }
        return null;
    }
}
