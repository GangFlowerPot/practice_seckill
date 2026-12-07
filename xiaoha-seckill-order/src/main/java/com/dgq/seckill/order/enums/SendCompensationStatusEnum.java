package com.dgq.seckill.order.enums;

import java.util.Objects;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 发送失败补偿状态枚举
 */
@Getter
@AllArgsConstructor
public enum SendCompensationStatusEnum {

    RETRY_PENDING(0, "待重试"), // 待重试，等待定时任务捞起重发
    COMPENSATED(1, "已补偿"), // 已补偿，消息已重新发送成功
    MANUAL_PENDING(2, "转人工处理"), // 待人工处理，重发达到上限仍失败，不再自动重发
    ;

    private final Integer status;

    private final String description;

    /**
     * 根据状态值获取枚举
     * @param status
     * @return
     */
    public static SendCompensationStatusEnum getByStatus(Integer status) {
        for (SendCompensationStatusEnum value : values()) {
            if (Objects.equals(value.getStatus(), status)) {
                return value;
            }
        }
        return null;
    }
}
