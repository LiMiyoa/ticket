package com.campus.ticket.order.client.fallback;

import com.campus.ticket.common.api.Result;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.order.client.CreditClient;
import com.campus.ticket.order.dto.CreditChangeDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * credit-service 降级。积分服务异常时返回错误码，触发 Seata 全局回滚，
 * 保证「名额没扣、订单不落库」，避免超卖与脏数据。
 */
@Slf4j
@Component
public class CreditClientFallbackFactory implements FallbackFactory<CreditClient> {

    @Override
    public CreditClient create(Throwable cause) {
        return new CreditClient() {
            @Override
            public Result<Integer> deduct(CreditChangeDTO request) {
                log.error("积分服务扣减失败, request={}", request, cause);
                return Result.fail(ResultCode.REMOTE_ERROR, "积分服务暂不可用，请稍后重试");
            }

            @Override
            public Result<Integer> refund(CreditChangeDTO request) {
                log.error("积分服务返还失败, request={}", request, cause);
                return Result.fail(ResultCode.REMOTE_ERROR, "积分服务暂不可用，请稍后重试");
            }

            @Override
            public Result<Integer> penalty(CreditChangeDTO request) {
                log.error("积分服务扣罚失败, request={}", request, cause);
                return Result.fail(ResultCode.REMOTE_ERROR, "积分服务暂不可用");
            }

            @Override
            public Result<Integer> score(Long userId) {
                log.error("积分服务查询失败, userId={}", userId, cause);
                return Result.fail(ResultCode.REMOTE_ERROR, "积分服务暂不可用");
            }
        };
    }
}
