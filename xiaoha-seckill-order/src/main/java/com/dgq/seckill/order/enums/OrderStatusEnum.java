package com.dgq.seckill.order.enums;

import cn.hutool.db.sql.Order;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 订单状态枚举
 */
@Getter
@AllArgsConstructor
public enum OrderStatusEnum {

    SECKILL_FAILED(-2, "秒杀失败"),
    PROCESSING(-1, "处理中"),
    PENDING_PAYMENT(0, "待支付"),
    PENDING_SHIPMENT(1, "待发货"),
    SHIPPED(2, "已发货"),
    RECEIVED(3, "已收货"),
    REFUNDED(4, "已退款"),
    CANCELLED(5, "已取消"),
    CLOSED(6, "已关闭"),
    ;
    private final Integer status;

    private final String description;

    public static String getDescriptionByStatus(Integer status) {
        OrderStatusEnum statusEnum = getByStatus(status);
        return statusEnum == null ? "未知状态" : statusEnum.getDescription();
    }

    public static OrderStatusEnum getByStatus(Integer status) {
        for (OrderStatusEnum value : values()) {
            if (value.getStatus().equals(status)) {
                return value;
            }
        }
        return null;
    }
}
