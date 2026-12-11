package com.campus.ticket.order.client.fallback;

import com.campus.ticket.common.api.Result;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.order.client.ActivityClient;
import com.campus.ticket.order.dto.ActivityInfo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * activity-service 降级。Sentinel 熔断或远程异常时走到这里，
 * 返回带错误码的 Result，由 {@code RemoteResults} 转成异常并触发全局事务回滚。
 */
@Slf4j
@Component
public class ActivityClientFallbackFactory implements FallbackFactory<ActivityClient> {

    @Override
    public ActivityClient create(Throwable cause) {
        return new ActivityClient() {
            @Override
            public Result<ActivityInfo> get(Long id) {
                log.error("活动服务查询失败, id={}", id, cause);
                return Result.fail(ResultCode.REMOTE_ERROR, "活动服务暂不可用");
            }

            @Override
            public Result<Boolean> deductStock(Long id) {
                log.error("活动服务扣减名额失败, id={}", id, cause);
                return Result.fail(ResultCode.REMOTE_ERROR, "名额扣减失败");
            }

            @Override
            public Result<Boolean> restoreStock(Long id) {
                log.error("活动服务回补名额失败, id={}", id, cause);
                return Result.fail(ResultCode.REMOTE_ERROR, "名额回补失败");
            }

            @Override
            public Result<Long> preDeduct(Long id) {
                log.warn("活动服务 Redis 预扣不可用，降级由数据库兜底, id={}", id);
                return Result.ok(-1L);
            }

            @Override
            public Result<Long> preRestore(Long id) {
                log.warn("活动服务 Redis 回补不可用, id={}", id);
                return Result.ok(-1L);
            }
        };
    }
}
