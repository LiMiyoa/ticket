package com.campus.ticket.activity.controller;

import com.campus.ticket.activity.dto.ActivityInnerVO;
import com.campus.ticket.activity.service.ActivityService;
import com.campus.ticket.activity.service.StockRedisService;
import com.campus.ticket.common.api.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 服务间内部接口。网关只路由 /api/**，因此 /inner/** 不会暴露到外网。
 */
@Slf4j
@RestController
@RequestMapping("/inner/activity")
@RequiredArgsConstructor
public class InnerActivityController {

    private final ActivityService activityService;
    private final StockRedisService stockRedisService;

    @GetMapping("/{id}")
    public Result<ActivityInnerVO> get(@PathVariable Long id) {
        return Result.ok(activityService.innerGet(id));
    }

    /* ---------- Seata 分支事务：数据库名额 ---------- */

    @PutMapping("/{id}/stock/deduct")
    public Result<Boolean> deductStock(@PathVariable Long id) {
        activityService.deductStock(id);
        return Result.ok(Boolean.TRUE);
    }

    @PutMapping("/{id}/stock/restore")
    public Result<Boolean> restoreStock(@PathVariable Long id) {
        activityService.restoreStock(id);
        // Redis 预扣缓存同步回补，否则「取消报名」后缓存比数据库少 1，
        // 反复取消会把缓存耗到 0，导致数据库仍有名额但报名被提前拦截。
        stockRedisService.restore(id, 1);
        return Result.ok(Boolean.TRUE);
    }

    /* ---------- 全局事务之前的 Redis 预扣（快速失败） ---------- */

    /**
     * Redis 预扣名额。
     *
     * @return 剩余名额；-1 表示缓存未初始化（由数据库兜底）；0 表示名额不足
     */
    @PutMapping("/{id}/stock/pre-deduct")
    public Result<Long> preDeduct(@PathVariable Long id) {
        return Result.ok(stockRedisService.tryDeduct(id, 1));
    }

    /** Redis 名额回补（全局事务失败时调用）。 */
    @PutMapping("/{id}/stock/pre-restore")
    public Result<Long> preRestore(@PathVariable Long id) {
        stockRedisService.restore(id, 1);
        return Result.ok(1L);
    }
}
