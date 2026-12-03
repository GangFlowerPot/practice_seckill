package com.dgq.seckill.common.utils;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 日期时间工具类
 */
public class DateTimeUtils {

    private static final ZoneId BUSSINESS_ZONE_ID = ZoneId.of("Asia/Shanghai");

    private DateTimeUtils() {
    }

    // 将业务本地时间转换为 Unix 毫秒时间戳
    public static long toEpochMilli(LocalDateTime localDateTime) {
        return localDateTime.atZone(BUSSINESS_ZONE_ID)
                .toInstant()
                .toEpochMilli();
    }
}
