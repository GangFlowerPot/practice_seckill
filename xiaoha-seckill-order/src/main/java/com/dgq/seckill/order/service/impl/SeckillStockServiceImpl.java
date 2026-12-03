package com.dgq.seckill.order.service.impl;

import java.util.List;
import java.util.Objects;

import org.springframework.boot.autoconfigure.cache.CacheProperties.Redis;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import com.dgq.seckill.common.constant.RedisKeyConstants;
import com.dgq.seckill.common.utils.JsonUtils;
import com.dgq.seckill.order.enums.SeckillStockCompensationResultEnum;
import com.dgq.seckill.order.enums.SeckillStockDeductResultEnum;
import com.dgq.seckill.order.model.dto.SeckillOrderMqDTO;
import com.dgq.seckill.order.service.SeckillStockService;

import cn.hutool.extra.ssh.JschUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class SeckillStockServiceImpl implements SeckillStockService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    // 秒杀库存预扣 lua 脚本
    private final DefaultRedisScript<Long> seckillPreDeductStockScript;

    // 秒杀库存预扣回补 lua 脚本
    private final DefaultRedisScript<Long> seckillCompensatePreDeductStockScript;

    public SeckillStockServiceImpl() {
        this.seckillPreDeductStockScript = new DefaultRedisScript<>();
        this.seckillPreDeductStockScript.setLocation(new ClassPathResource("lua/seckill_pre_deduct_stock.lua"));
        this.seckillPreDeductStockScript.setResultType(Long.class);

        this.seckillCompensatePreDeductStockScript = new DefaultRedisScript<>();
        this.seckillCompensatePreDeductStockScript.setLocation(
            new ClassPathResource("lua/seckill_compensate_pre_deduct_stock.lua"));
        this.seckillCompensatePreDeductStockScript.setResultType(Long.class);
    }

    /**
     * redis lua 原子预扣库存
     * @param activityId
     * @param goodsId
     * @return
     */
    @Override
    public SeckillStockDeductResultEnum proDeductStock(SeckillOrderMqDTO seckillOrderMqDTO,
        Long userOrderTtlSeconds, Long activityBeginTimeMillis, Long activityEndTimeMillis) {
        Long activityId = seckillOrderMqDTO.getActivityId();
        Long goodsId = seckillOrderMqDTO.getGoodsId();
        Long userId = seckillOrderMqDTO.getUserId();
        // 构建库存 redis key
        String stockKey = RedisKeyConstants.buildSeckillStockKey(activityId, goodsId);
        // 构建用户购买标记 key
        String userOrderKey = RedisKeyConstants.buildSeckillUserOrderKey(activityId, goodsId, userId);

        // 构建待回补上下文 Key
        String compensationKey = RedisKeyConstants.buildSeckillOrderCompensationKey(seckillOrderMqDTO.getOrderNo());

        // 构建秒杀商品售罄标记 key
        String soldOutKey = RedisKeyConstants.buildSeckillSoldOutKey(activityId, goodsId);

        // 执行 lua 脚本
        Long resultCode = stringRedisTemplate.execute(seckillPreDeductStockScript,
                List.of(stockKey, userOrderKey, compensationKey, soldOutKey), String.valueOf(userOrderTtlSeconds),
                String.valueOf(activityBeginTimeMillis), String.valueOf(activityEndTimeMillis),
                JsonUtils.toJsonString(seckillOrderMqDTO), seckillOrderMqDTO.getOrderNo());

        if (Objects.isNull(resultCode)) {
            throw new IllegalStateException("执行秒杀库存预扣 lua 脚本失败");
        }

        SeckillStockDeductResultEnum result = SeckillStockDeductResultEnum.getByCode(resultCode);
        if (Objects.isNull(result)) {
            throw new IllegalStateException("秒杀库存预扣 lua 脚本返回位置结果码：" + resultCode);
        }

        if (Objects.equals(result, SeckillStockDeductResultEnum.STOCK_NOT_PREHEATED)) { // 库存未预热
            log.warn("==> 秒杀库存未预热，key：{}", stockKey);
        } else if (Objects.equals(result, SeckillStockDeductResultEnum.REPEATED_ORDER)) { // 重复参与秒杀
            log.info("==> 重复参与秒杀，userId：{}，activityId：{}，goodsId：{}", userId, activityId, goodsId);
        } else {
            log.info("==> 秒杀库存预扣完成，key：{}，result：{}", stockKey, result.getDescription());
        }

        return result;
    }

    @Override
    public SeckillStockCompensationResultEnum compensatePreDeductStock(
        Long activityId, Long goodsId, Long userId, String orderNo) {
        // 构建库存 Redis Key
        String stockKey = RedisKeyConstants.buildSeckillStockKey(activityId, goodsId);
        // 构建用户购买标记 Redis Key
        String userOrderKey = RedisKeyConstants.buildSeckillUserOrderKey(activityId, goodsId, userId);
        // 构建秒杀商品售罄标记 Key
        String soldOutKey = RedisKeyConstants.buildSeckillSoldOutKey(activityId, goodsId);

        // 执行回补 lua 脚本
        Long resultCode  = stringRedisTemplate.execute(seckillCompensatePreDeductStockScript,
                                                      List.of(stockKey, userOrderKey, soldOutKey), orderNo);
        if (Objects.isNull(resultCode)) {
            throw new IllegalStateException("执行秒杀库存回补 lua 脚本失败");
        }

        // 获取返回值对应枚举
        SeckillStockCompensationResultEnum result = SeckillStockCompensationResultEnum.getByCode(resultCode);
        if (Objects.isNull(result)) {
            throw new IllegalStateException("秒杀库存回补 lua 脚本返回位置结果码：" + resultCode);
        }

        log.info("==> 秒杀库存回补完成，stockKey：{}，userOrderKey：{}，result：{}",
                stockKey, userOrderKey, result.getDescription());

        return result;
    }

}
