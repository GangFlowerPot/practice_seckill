package com.dgq.seckill.goods.utils;

import cn.hutool.core.util.StrUtil;

/**
 * 秒杀商品库存展示工具类
 */
public class SeckillGoodsStockUtils {

    private SeckillGoodsStockUtils() {}

    public static Integer resolveDisplayStock(String stockValue, Integer fallbackStock) {
        if (StrUtil.isBlank(stockValue)) {
            return fallbackStock;
        }

        try {
            return Math.max(Integer.parseInt(stockValue), 0);
        } catch (NumberFormatException e) {
            return fallbackStock;
        }
    }
}
