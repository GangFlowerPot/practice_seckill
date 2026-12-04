package com.dgq.seckill.order.service;

import com.dgq.seckill.common.utils.Response;
import com.dgq.seckill.order.model.dto.SeckillOrderMqDTO;
import com.dgq.seckill.order.model.vo.*;

public interface OrderService {

    Response<DoSeckillRspVo> doSeckill(DoSeckillReqVo reqVo);

    void createSeckillOrder(SeckillOrderMqDTO message);

    Response<FindSeckillOrderResultRspVO> findSeckillOrderResult(FindSeckillOrderResultReqVO reqVO);

    // 获取秒杀令牌
    Response<GetSeckillTokenRspVO> getSeckillToken(GetSeckillTokenReqVO reqVO);
}
