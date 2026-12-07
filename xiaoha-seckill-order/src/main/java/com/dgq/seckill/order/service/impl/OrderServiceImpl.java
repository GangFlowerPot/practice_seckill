package com.dgq.seckill.order.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;

import com.dgq.seckill.common.config.RabbitMQConfig;
import com.dgq.seckill.common.constant.RedisKeyConstants;
import com.dgq.seckill.common.domain.dataobject.GoodsDO;
import com.dgq.seckill.common.domain.dataobject.SeckillActivityDO;
import com.dgq.seckill.common.domain.dataobject.SeckillGoodsDO;
import com.dgq.seckill.common.domain.dataobject.SeckillOrderDO;
import com.dgq.seckill.common.domain.mapper.GoodsDOMapper;
import com.dgq.seckill.common.domain.mapper.SeckillActivityDOMapper;
import com.dgq.seckill.common.domain.mapper.SeckillGoodsDOMapper;
import com.dgq.seckill.common.domain.mapper.SeckillOrderDOMapper;
import com.dgq.seckill.common.enums.ResponseCodeEnum;
import com.dgq.seckill.common.exception.BizException;
import com.dgq.seckill.common.model.dto.SeckillActivityGoodsMetaDTO;
import com.dgq.seckill.common.utils.DateTimeUtils;
import com.dgq.seckill.common.utils.JsonUtils;
import com.dgq.seckill.common.utils.Response;
import com.dgq.seckill.order.enums.OrderStatusEnum;
import com.dgq.seckill.order.enums.SeckillStockDeductResultEnum;
import com.dgq.seckill.order.model.dto.SeckillOrderMqDTO;
import com.dgq.seckill.order.model.vo.*;
import com.dgq.seckill.order.mq.SeckillOrderMessageSender;
import com.dgq.seckill.order.service.*;
import com.dgq.seckill.order.utils.OrderLockUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.BrokerEvent;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class OrderServiceImpl implements OrderService {

    // 用户维度限流：10 秒内最多请求 5 次
    public static final long USER_RATE_LIMIT_MAX_COUNT = 5;

    private static final long USER_RATE_LIMIT_WINDOW_SECONDS = 10;

    // IP 维度限流：10 秒内最多请求 50 次
    private static final long IP_RATE_LIMIT_MAX_COUNT = 50;

    private static final long IP_RATE_LIMIT_WINDOW_SECONDS = 10;

    // 秒杀令牌随机数生成器
    private static final SecureRandom SECKILL_TOKEN_RANDOM = new SecureRandom();

    // 秒杀令牌校验并删除 lua 脚本
    private final DefaultRedisScript<Long> seckillCheckTokenScript;

    // 秒杀令牌大闸 lua 脚本
    private final DefaultRedisScript<String> seckillTokenGateScript;

    public OrderServiceImpl() {
        this.seckillCheckTokenScript = new DefaultRedisScript<>();
        this.seckillCheckTokenScript.setLocation(new ClassPathResource("lua/seckill_check_token.lua"));
        this.seckillCheckTokenScript.setResultType(Long.class);

        this.seckillTokenGateScript = new DefaultRedisScript<>();
        this.seckillTokenGateScript.setLocation(new ClassPathResource("lua/seckill_token_gate.lua"));
        this.seckillTokenGateScript.setResultType(String.class);
    }

    @Resource
    private SeckillActivityDOMapper seckillActivityDOMapper;

    @Resource
    private SeckillGoodsDOMapper seckillGoodsDOMapper;

    @Resource
    private GoodsDOMapper goodsDOMapper;

    @Resource
    private SeckillOrderDOMapper seckillOrderDOMapper;

    @Resource
    private TransactionTemplate transactionTemplate;

    @Resource
    private OrderLockUtils orderLockUtils;

    @Resource
    private RabbitTemplate rabbitTemplate;

    @Resource
    private SeckillOrderMessageSender seckillOrderMessageSender;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private SeckillOrderResultNotifyService seckillOrderResultNotifyService;

    @Resource
    private SeckillStockService seckillStockService;

    @Resource
    private SeckillRateLimitService seckillRateLimitService;

    @Resource(name = "seckillOrderQueueDrainExecutor")
    private ThreadPoolTaskExecutor seckillOrderQueueDrainExecutor;

    @Resource
    private SeckillCaptchaService seckillCaptchaService;

    @Override
//    @Transactional(rollbackFor = Exception.class)
    /**
     * NOTICE
     * @Transactional 注解是声明式事务，它作用于整个方法，无法精确控制方法内部某几行代码的事务边界。
     * 而 TransactionTemplate 是编程式事务，可以在方法内部任意位置开启和提交事务，
     */
    public Response<DoSeckillRspVo> doSeckill(DoSeckillReqVo reqVo) {
        // 获取登录用户 id
        long userId = StpUtil.getLoginIdAsLong();

        try {
            // 将秒杀下单核心逻辑，提交到固定大小线程池中，限制同一时刻真正进入下单链路的请求数量
            return seckillOrderQueueDrainExecutor.submit(() -> doSeckillInternal(reqVo, userId)).get();
        } catch (RejectedExecutionException e) {
            // 线程池队列已满，说明当前瞬时请求过多，直接快速失败
            log.warn("==> 秒杀下单队列泄洪线程池已满，activityId：{}，goodsId：{}，userId：{}",
                    reqVo.getActivityId(), reqVo.getGoodsId(), userId);
            throw new BizException(ResponseCodeEnum.SECKILL_SYSTEM_BUSY);
        } catch (InterruptedException e) {
            // 当前请求线程被中断，快速失败
            Thread.currentThread().interrupt();
            log.warn("==> 秒杀下单任务被中断，activityId：{}，goodsId：{}，userId：{}",
                    reqVo.getActivityId(), reqVo.getGoodsId(), userId);
            throw new BizException(ResponseCodeEnum.SECKILL_SYSTEM_BUSY);
        } catch (ExecutionException e) {
            // 线程内部执行错误，业务异常需要原样抛出
            Throwable cause = e.getCause();

            if (cause instanceof BizException bizException) {
                throw bizException;
            }
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException("秒杀下单任务执行失败", cause);
        }
    }

    /**
     * 真正执行秒杀下单逻辑
     * @param reqVo
     * @param userId
     * @return
     */
    private Response<DoSeckillRspVo> doSeckillInternal(DoSeckillReqVo reqVo, Long userId) {
        Long activityId = reqVo.getActivityId();
        Long goodsId = reqVo.getGoodsId();
        LocalDateTime now = LocalDateTime.now();

        // 1.获取当前登录用户id
        log.info("==> 当前登录用户id：{}", userId);

        // 校验秒杀令牌
        checkSeckillToken(activityId, goodsId, userId, reqVo.getToken());

        // 从 Redis 中查询秒杀商品元数据
        String redisKey = RedisKeyConstants.buildSeckillActivityGoodsMetaKey(activityId, goodsId);
        String cachedValue = stringRedisTemplate.opsForValue().get(redisKey);

        if (StrUtil.isBlank(cachedValue)) {
            log.error("==> 秒杀下单入口元数据未预热，key：{}", redisKey);
            throw new IllegalStateException("秒杀下单入口元数据未预热，请先预热活动！");
        }

        // 转换 JSON 字符串为实体类
        SeckillActivityGoodsMetaDTO activityGoodsMetaDTO =
            JsonUtils.parseObject(cachedValue, SeckillActivityGoodsMetaDTO.class);

        // 根据活动结束时间，来计算用户购买标记缓存的 TTL，覆盖整个秒杀活动周期
        Long userOrderTtlSeconds = RedisKeyConstants.calculateTtlSeconds(activityGoodsMetaDTO.getEndTime());

        // 由于业务需求，避免售罄标记，抢在活动状态校验、一人一单之前返回，不然提示信息，对用户不友好
        // 校验活动开始、结束时间
        if (now.isBefore(activityGoodsMetaDTO.getBeginTime())) {
            throw new BizException(ResponseCodeEnum.SECKILL_ACTIVITY_NOT_STARTED);
        }

        if (!now.isBefore(activityGoodsMetaDTO.getEndTime())) {
            throw new BizException(ResponseCodeEnum.SECKILL_ACTIVITY_ENDED);
        }

        // 如果用户已经参与过本场秒杀时，优先返回重复参与，而不是被售罄标记拦截
        String userOrderKey = RedisKeyConstants.buildSeckillUserOrderKey(activityId, goodsId, userId);
        if (stringRedisTemplate.hasKey(userOrderKey)) {
            throw new BizException(ResponseCodeEnum.SECKILL_ORDER_DUPLICATE);
        }

        // 秒杀商品已经售罄时，直接快速失败，不再继续生成 orderNo 和执行 lua 脚本
        String soldOutKey = RedisKeyConstants.buildSeckillSoldOutKey(activityId, goodsId);
        if (stringRedisTemplate.hasKey(soldOutKey)) {
            log.info("==> 秒杀商品已售罄，命中售罄标记快速失败，key：{}", soldOutKey);
            throw new BizException(ResponseCodeEnum.SECKILL_GOODS_SOLD_OUT);
        }
        // 使用 hutool 提供的工具方法，用过雪花算法生成订单号
        String orderNo = IdUtil.getSnowflakeNextIdStr();

        // 构建消息体
        SeckillOrderMqDTO seckillOrderMqDTO = SeckillOrderMqDTO.builder()
            .userId(userId)
            .activityId(activityId)
            .seckillGoodsId(activityGoodsMetaDTO.getSeckillGoodsId())
            .seckillPrice(activityGoodsMetaDTO.getSeckillPrice())
            .goodsId(goodsId)
            .goodsName(activityGoodsMetaDTO.getGoodsName())
            .goodsImg(activityGoodsMetaDTO.getGoodsImg())
            .orderNo(orderNo)
            .requestTime(now)
            .build();

        // 执行 Redis Lua 脚本：原子校验一人一单并预扣库存
        SeckillStockDeductResultEnum deductResult = seckillStockService.proDeductStock(
            seckillOrderMqDTO, userOrderTtlSeconds,
            DateTimeUtils.toEpochMilli(activityGoodsMetaDTO.getBeginTime()),
            DateTimeUtils.toEpochMilli(activityGoodsMetaDTO.getEndTime()));

        // 判断 lua 脚本执行结果
        // 秒杀过多还没开始
        if (Objects.equals(deductResult, SeckillStockDeductResultEnum.ACTIVITY_NOT_STARTED)) {
            throw new BizException(ResponseCodeEnum.SECKILL_ACTIVITY_NOT_STARTED);
        }

        // 秒杀活动已经结束
        if (Objects.equals(deductResult, SeckillStockDeductResultEnum.ACTIVITY_ENDED)) {
            throw new BizException(ResponseCodeEnum.SECKILL_ACTIVITY_ENDED);
        }

        // 已售罄
        if (Objects.equals(deductResult, SeckillStockDeductResultEnum.SOLD_OUT)) {
            throw new BizException(ResponseCodeEnum.SECKILL_GOODS_SOLD_OUT);
        }

        // 请勿重复参与秒杀
        if (Objects.equals(deductResult, SeckillStockDeductResultEnum.REPEATED_ORDER)) {
            throw new BizException(ResponseCodeEnum.SECKILL_ORDER_DUPLICATE);
        }

        // 记录异步处理状态，前端后续可以根据 orderNo 查询最终结果
        saveOrderStatus(userId, orderNo, OrderStatusEnum.PROCESSING.getStatus());

        // 发送 MQ，内部会携带 CorrelationData(orderNo)，方便生产者确认回调定位消息
        // Spring Retry 重试耗尽后，如果仍失败，会抛出原始的 AmqpException，在这里统一接住
        boolean isSendSuccess;
        try {
            isSendSuccess = seckillOrderMessageSender.send(seckillOrderMqDTO);
        } catch (Exception e) {
            // 多次重试后，仍然发送失败
            log.error("==> 秒杀下单消息发送失败，orderNo：{}", orderNo, e);
            isSendSuccess = false;
        }
        
        if (!isSendSuccess) {
            log.warn("==> 秒杀下单消息发送失败，已进入补偿链路，订单保持处理中，orderNo：{}", orderNo);
        }

        // 立即响应参数 ”处理中“，扣库存 + 建订单交给消费者异步处理
        return Response.success(
            DoSeckillRspVo.builder()
            .orderNo(orderNo)
            .status(OrderStatusEnum.PROCESSING.getStatus())
            .build());
    }

    /**
     * 秒杀下单入口限流
     * @param activityId 活动 id
     * @param goodsId 商品 ID
     * @param userId 用户 ID
     * @param clientIp 客户端 IP
     */
    private void checkSeckillRateLimit(Long activityId, Long goodsId, long userId, String clientIp) {
        // 用户维度限流
        String userRateLimitKey = RedisKeyConstants.buildSeckillRateLimitUserKey(activityId, goodsId, userId);
        boolean userAllowed = seckillRateLimitService.tryAcquire(userRateLimitKey,
                USER_RATE_LIMIT_MAX_COUNT, USER_RATE_LIMIT_WINDOW_SECONDS);

        // 请求过于频繁
        if (!userAllowed) {
            throw new BizException(ResponseCodeEnum.SECKILL_REQUEST_TOO_FREQUENT);
        }

        // IP 维度限流
        String ipRateLimitKey = RedisKeyConstants.buildSeckillRateLimitIpKey(activityId, goodsId, clientIp);
        boolean ipAllowed = seckillRateLimitService.tryAcquire(ipRateLimitKey,
                IP_RATE_LIMIT_MAX_COUNT, IP_RATE_LIMIT_WINDOW_SECONDS);

        // 请求过于频繁
        if (!ipAllowed) {
            throw new BizException(ResponseCodeEnum.SECKILL_REQUEST_TOO_FREQUENT);
        }
    }

    /**
     * 异步消费秒杀下单消息：扣减库存 + 创建订单
     * @param message
     */
    @Override
    public void createSeckillOrder(SeckillOrderMqDTO message) {
        long startTime = System.currentTimeMillis();
        Long activityId = message.getActivityId();
        Long goodsId = message.getGoodsId();
        Long userId = message.getUserId();
        String orderNo = message.getOrderNo();

        log.info("==> 消费秒杀下单消息，orderNo：{}，userId：{}，activityId：{}，goodsId：{}",
                orderNo, userId, activityId, goodsId);

        // 订单过期时间：当前时间 + 30分钟
        LocalDateTime expireTime = LocalDateTime.now().plusMinutes(30);

        // 编程式事务，精确控制事务边界
        try {
            SeckillOrderDO orderDO = transactionTemplate.execute(status -> {
                // 7.扣减库存
                long deductStatTime = System.currentTimeMillis();

                int count = seckillGoodsDOMapper.deductStock(message.getSeckillGoodsId());

                long deductCost = System.currentTimeMillis() - deductStatTime;
                log.info("#### 秒杀扣库存耗时：orderNo：{}，seckillGoodsId：{}，cost：{}",
                        orderNo, message.getSeckillGoodsId(), deductCost);
                if (count == 0) {
                    log.info("==> 扣减库存失败，商品已售罄或已下架，orderN：{}", orderNo);
                    return null;
                }

                // 8.创建订单
                SeckillOrderDO order = SeckillOrderDO.builder()
                        .userId(userId)
                        .activityId(activityId)
                        .goodsId(goodsId)
                        .orderNo(orderNo)
                        .seckillPrice(message.getSeckillPrice())
                        .goodsName(message.getGoodsName())
                        .goodsImg(message.getGoodsImg())
                        .status(OrderStatusEnum.PENDING_PAYMENT.getStatus())
                        .expireTime(expireTime)
                        .isDeleted(0)
                        .createTime(LocalDateTime.now())
                        .updateTime(LocalDateTime.now())
                        .build();

                seckillOrderDOMapper.insert(order);
                return order;
            });
            // 扣库存失败，更新 redis 中订单状态为秒杀失败
            if (Objects.isNull(orderDO)) {
                saveOrderStatus(userId, orderNo, OrderStatusEnum.SECKILL_FAILED.getStatus());

                // 清理 Redis 中的回补上下文
                deleteCompensationContext(orderNo);
                
                // 推送 sse 结果
                seckillOrderResultNotifyService.notifyOrderResult(userId,
                                                                 buildStatusResult(orderNo, OrderStatusEnum.SECKILL_FAILED));
                return ;
            }
            // 订单创建成功，更新 redis 中订单状态为待支付
            saveOrderStatus(userId, orderNo, OrderStatusEnum.PENDING_PAYMENT.getStatus());

            // 消费者已经正常落库，删除待回补上下文，避免 Redis 中残留无效数据，占着内存
            deleteCompensationContext(orderNo);

            // 推送 sse 结果
            seckillOrderResultNotifyService.notifyOrderResult(userId, buildOrderResult(orderDO));
            log.info("==> 异步秒杀下单成功，orderNo：{}", orderNo);

        } catch (DuplicateKeyException e) {
            // 幂等兜底：order_no 唯一索引命中，说明是重复投递的消息
            // 直接当做成功处理，不再抛异常，避免消费者把消息无限重投
            log.warn("==> 重复消费秒杀消息，订单已存在，幂等返回，orderNo：{}", orderNo);

            // 不能直接写 PENDING_PAYMENT，避免把已支付、已取消等状态回退
            SeckillOrderDO existedOrderDO = seckillOrderDOMapper.selectByOrderNoAndUserId(orderNo, userId);
            if (Objects.nonNull(existedOrderDO)) {
                saveOrderStatus(userId, orderNo, existedOrderDO.getStatus());

                // 清理 Redis 中的回补上下文
                deleteCompensationContext(orderNo);
                // 推送 sse 结果
                seckillOrderResultNotifyService.notifyOrderResult(userId, buildOrderResult(existedOrderDO));
            } else {
                log.warn("==> 重复消费命中唯一索引，但未查询到当前用户订单，orderNo：{}，userId：{}",
                        orderNo, userId);
            }
        } finally {
            log.info("#### 秒杀订单消费链路总耗时，orderN：{}，cost：{} ms",
                    orderNo, System.currentTimeMillis() - startTime);
        }
    }

    private FindSeckillOrderResultRspVO buildOrderResult(SeckillOrderDO orderDO) {
        return FindSeckillOrderResultRspVO.builder()
            .orderId(orderDO.getId())
            .orderNo(orderDO.getOrderNo())
            .status(orderDO.getStatus())
            .statusDesc(OrderStatusEnum.getDescriptionByStatus(orderDO.getStatus()))
            .goodsId(orderDO.getGoodsId())
            .goodsName(orderDO.getGoodsName())
            .goodsImg(orderDO.getGoodsImg())
            .seckillPrice(orderDO.getSeckillPrice())
            .build();
    }

    private FindSeckillOrderResultRspVO buildStatusResult(String orderNo, OrderStatusEnum status) {
        return FindSeckillOrderResultRspVO.builder()
            .orderNo(orderNo)
            .status(status.getStatus())
            .statusDesc(status.getDescription())
            .build();
    }

    /**
     * 保存秒杀订单异步处理状态
     * @param userId 用户id
     * @param orderNo 订单编号
     * @param status 状态
     */
    private void saveOrderStatus(Long userId, String orderNo, Integer status) {
        String redisKey = RedisKeyConstants.SECKILL_ORDER_STATUS_PREFIX + userId + ":" + orderNo;
        stringRedisTemplate.opsForValue().set(redisKey, String.valueOf(status),
                RedisKeyConstants.SECKILL_ORDER_STATUS_TTL_MINUTES, TimeUnit.MINUTES);
    }

    /**
     * 查询秒杀订单处理结果
     * @param reqVO
     * @return
     */
    @Override
    public Response<FindSeckillOrderResultRspVO> findSeckillOrderResult(FindSeckillOrderResultReqVO reqVO) {
        String orderNo = reqVO.getOrderNo();
        long userId = StpUtil.getLoginIdAsLong();

        // 查询 redis 获取订单状态
        String redisKey = RedisKeyConstants.SECKILL_ORDER_STATUS_PREFIX + userId + ":" + orderNo;
        String orderStatus = stringRedisTemplate.opsForValue().get(redisKey);

        if (StrUtil.isNotBlank(orderStatus)) {
            OrderStatusEnum statusEnum = OrderStatusEnum.getByStatus(Integer.valueOf(orderStatus));

            // redis 中订单状态，如果是 PROCESSING 或 SECKILL_FAILED 直接返回
            if (OrderStatusEnum.PROCESSING.equals(statusEnum)
                || OrderStatusEnum.SECKILL_FAILED.equals(statusEnum)) {
                return Response.success(FindSeckillOrderResultRspVO.builder()
                                       .orderNo(orderNo)
                                       .status(statusEnum.getStatus())
                                       .statusDesc(statusEnum.getDescription())
                                       .build());
            }
        }

        // 如果是 PENDING_PAYMENT 待支付状态，继续回查订单表，返回完整订单信息
        SeckillOrderDO orderDO = seckillOrderDOMapper.selectByOrderNoAndUserId(orderNo, userId);

        // 如果表里没有订单记录，肯呢个消费者还没来得及消费，返回处理中……
        if (Objects.isNull(orderDO)) {
            return Response.success(FindSeckillOrderResultRspVO.builder()
                                   .orderNo(orderNo)
                                   .status(OrderStatusEnum.PROCESSING.getStatus())
                                   .statusDesc(OrderStatusEnum.PROCESSING.getDescription())
                                   .build());
        }

        return Response.success(FindSeckillOrderResultRspVO.builder()
                               .orderId(orderDO.getId())
                               .orderNo(orderDO.getOrderNo())
                               .status(orderDO.getStatus())
                               .statusDesc(OrderStatusEnum.getDescriptionByStatus(orderDO.getStatus()))
                               .goodsId(orderDO.getGoodsId())
                               .goodsName(orderDO.getGoodsName())
                               .goodsImg(orderDO.getGoodsImg())
                               .seckillPrice(orderDO.getSeckillPrice())
                               .build());
    }

    /**
     * 删除秒杀订单待回补上下文
     * @param orderNo
     */
    private void deleteCompensationContext(String orderNo) {
        String compensationKey = RedisKeyConstants.buildSeckillOrderCompensationKey(orderNo);
        stringRedisTemplate.delete(compensationKey);
    }

    @Override
    public Response<GetSeckillTokenRspVO> getSeckillToken(GetSeckillTokenReqVO reqVO) {
        Long activityId = reqVO.getActivityId();
        Long goodsId = reqVO.getGoodsId();
        long userId = StpUtil.getLoginIdAsLong();

        // 获取秒杀令牌前，先校验行为验证码，避免脚本直接高频刷新 token
        // seckillCaptchaService.verify(reqVO.getCaptchaId());

        // 从 Redis 中查询秒杀商品元数据，确认该活动商品已经预热
        String redisKey = RedisKeyConstants.buildSeckillActivityGoodsMetaKey(activityId, goodsId);
        String cachedValue = stringRedisTemplate.opsForValue().get(redisKey);
        if (StrUtil.isBlank(cachedValue)) {
            log.error("==> 秒杀下单入口元数据未预热，key：{}", redisKey);
            throw new IllegalStateException("秒杀下单入口元数据未预热，请先预热活动");
        }
        SeckillActivityGoodsMetaDTO activityGoodsMetaDTO = JsonUtils.parseObject(
            cachedValue, SeckillActivityGoodsMetaDTO.class);

        // 获取令牌前，先校验活动时间，避免活动未开始，或已结束时继续发放令牌
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(activityGoodsMetaDTO.getBeginTime())) {
            throw new BizException(ResponseCodeEnum.SECKILL_ACTIVITY_NOT_STARTED);
        }

        if (!now.isBefore(activityGoodsMetaDTO.getEndTime())) {
            throw new BizException(ResponseCodeEnum.SECKILL_ACTIVITY_ENDED);
        }

        // 构建秒杀令牌 key
        String tokenKey = RedisKeyConstants.buildSeckillOrderTokenKey(activityId, goodsId, userId);
        // 构建令牌大闸 key
        String tokenGateKey = RedisKeyConstants.buildSeckillTokenGateKey(activityId, goodsId);
        // 先生成一个候选秒杀令牌，至于是否写入 Redis，在 lua 脚本中去原子判断
        String candidateToken  = generateSeckillToken();

        // 执行 lua 脚本
        String tokenGateResult = stringRedisTemplate.execute(seckillTokenGateScript, List.of(tokenKey, tokenGateKey),
                candidateToken, String.valueOf(RedisKeyConstants.SECKILL_ORDER_TOKEN_TTL_SECONDS));

        return buildTokenGateResponse(
            tokenGateResult, userId, activityId, goodsId, tokenKey, tokenGateKey);
    }

    /**
     * 构建秒杀令牌大闸响应
     *
     * @param tokenGateResult
     * @param userId
     * @param activityId
     * @param goodsId
     * @param tokenKey
     * @param tokenGateKey
     * @return
     */
    private Response<GetSeckillTokenRspVO> buildTokenGateResponse(String tokenGateResult, long userId, Long activityId,
            Long goodsId, String tokenKey, String tokenGateKey) {
        if (StrUtil.isBlank(tokenGateResult)) {
            throw new IllegalStateException("执行秒杀令牌大闸 lua 脚本失败");
        }

        // 分割 lua 执行结果
        String[] resultArr = tokenGateResult.split("\\|", -1);
        if (resultArr.length != 3) {
            throw new IllegalStateException("秒杀令牌大闸 lua 脚本返回格式错误：" + tokenGateResult);
        }

        // 返回码
        Long resultCode = Long.valueOf(resultArr[0]);
        // 秒杀令牌
        String token = resultArr[1];
        // 过期时间
        Long expireSeconds = Long.valueOf(resultArr[2]);

        if (Objects.equals(resultCode, -1L)) {
            log.error("==> 秒杀令牌大闸未预热，key：{}", tokenGateKey);
            throw new IllegalStateException("秒杀令牌大闸未预热，请先预热活动");
        }

        if (Objects.equals(resultCode, -0L)) {
            log.error("==> 秒杀令牌大闸名额已发完，key：{}", tokenGateKey);
            throw new BizException(ResponseCodeEnum.SECKILL_TOKEN_GATE_EMPTY);
        }

        if (Objects.equals(resultCode, 2L)) {
            log.error("==> 当前用户已存在有效秒杀令牌，userId：{}，activityId：{}，goodsId：{}，tokenKey：{}",
                      userId, activityId, goodsId, tokenKey);
        } else if (Objects.equals(resultCode, 1L)) {
            log.info("==> 生成秒杀令牌，userId：{}，activityId：{}，goodsId：{}，tokenKey：{}",
                    userId, activityId, goodsId, tokenKey);
        } else {
            throw new IllegalStateException("秒杀令牌大闸 lua 脚本返回未知结果吗：" + resultCode);
        }

        return Response.success(GetSeckillTokenRspVO.builder()
                                .token(token)
                                .expireSeconds(resolveTokenExpireSeconds(expireSeconds))
                                .build()
                               );
    }

    /**
     * 解析秒杀令牌剩余过期时间
     *
     * @param expireSeconds
     * @return
     */
    private Long resolveTokenExpireSeconds(Long expireSeconds) {
        if (Objects.isNull(expireSeconds) || expireSeconds <=0 ) {
            return RedisKeyConstants.SECKILL_ORDER_TOKEN_TTL_SECONDS;
        }
        return expireSeconds;
    }

    /**
     * 校验秒杀令牌
     * @param activityId
     * @param goodsId
     * @param userId
     * @param token
     */
    private void checkSeckillToken(Long activityId, Long goodsId, Long userId, String token) {
        // 构建当前用户、当前活动、当前商品对应的令牌 key
        String tokenKey = RedisKeyConstants.buildSeckillOrderTokenKey(activityId, goodsId, userId);

        // 通过 lua 脚本，来原子性的完成 “比对令牌 + 删除令牌”
        Long result = stringRedisTemplate.execute(seckillCheckTokenScript, List.of(tokenKey), token);
        if (Objects.isNull(result)) {
            throw new IllegalStateException("执行秒杀令牌校验 lua 脚本失败");
        }

        // 返回 0，表示令牌不存在、已过期、已被使用过，或者请求中的令牌不正确
        if (!Objects.equals(result, 1L)) {
            log.warn("==》 秒杀令牌校验失败，userId：{}，activityId：{}，goodsId：{}，tokenKey：{}",
                    userId, activityId, goodsId, tokenKey);
            throw new BizException(ResponseCodeEnum.SECKILL_TOKEN_INVALID);
        }

        log.info("==》 秒杀令牌校验通过并删除，userId：{}，activityId：{}，goodsId：{}，tokenKey：{}",
                userId, activityId, goodsId, tokenKey);
    }
    /**
     * 生成秒杀令牌
     * @return
     */
    private String generateSeckillToken() {
        // 使用 SecureRandom 生成 32 字节随机数，尽量让令牌无规律，防止被猜测到
        byte[] bytes = new byte[32];
        SECKILL_TOKEN_RANDOM.nextBytes(bytes);

        // 转成字符串
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
