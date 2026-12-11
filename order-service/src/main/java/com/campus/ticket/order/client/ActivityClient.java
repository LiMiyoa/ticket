package com.campus.ticket.order.client;

import com.campus.ticket.common.api.Result;
import com.campus.ticket.order.client.fallback.ActivityClientFallbackFactory;
import com.campus.ticket.order.dto.ActivityInfo;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;

/**
 * 活动服务内部接口。
 * <p>deductStock / restoreStock 在 Seata 全局事务中调用，属于分支事务；
 * preDeduct / preRestore 是全局事务之前的 Redis 预扣，用于快速失败。</p>
 */
@FeignClient(name = "activity-service", path = "/inner/activity",
        fallbackFactory = ActivityClientFallbackFactory.class)
public interface ActivityClient {

    @GetMapping("/{id}")
    Result<ActivityInfo> get(@PathVariable("id") Long id);

    @PutMapping("/{id}/stock/deduct")
    Result<Boolean> deductStock(@PathVariable("id") Long id);

    @PutMapping("/{id}/stock/restore")
    Result<Boolean> restoreStock(@PathVariable("id") Long id);

    @PutMapping("/{id}/stock/pre-deduct")
    Result<Long> preDeduct(@PathVariable("id") Long id);

    @PutMapping("/{id}/stock/pre-restore")
    Result<Long> preRestore(@PathVariable("id") Long id);
}
