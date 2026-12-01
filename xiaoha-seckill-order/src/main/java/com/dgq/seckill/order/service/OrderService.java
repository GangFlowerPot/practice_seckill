package com.dgq.seckill.order.service;

import com.dgq.seckill.common.utils.Response;
import com.dgq.seckill.order.model.dto.SeckillOrderMqDTO;
import com.dgq.seckill.order.model.vo.DoSeckillReqVo;
import com.dgq.seckill.order.model.vo.DoSeckillRspVo;
import com.dgq.seckill.order.model.vo.FindSeckillOrderResultReqVO;
import com.dgq.seckill.order.model.vo.FindSeckillOrderResultRspVO;

public interface OrderService {

    Response<DoSeckillRspVo> doSeckill(DoSeckillReqVo reqVo);

    void createSeckillOrder(SeckillOrderMqDTO message);

    Response<FindSeckillOrderResultRspVO> findSeckillOrderResult(FindSeckillOrderResultReqVO reqVO);
}
