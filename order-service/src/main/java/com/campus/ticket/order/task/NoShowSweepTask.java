package com.campus.ticket.order.task;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.ticket.order.entity.EnrollmentOrder;
import com.campus.ticket.order.mapper.EnrollmentOrderMapper;
import com.campus.ticket.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 爽约判定兜底扫描。
 * <p>主链路依赖 RabbitMQ 延迟消息；如果消息丢失、RabbitMQ 未启用延迟插件或消费者异常，
 * 这个定时任务保证「活动结束后仍未核销」的订单最终会被判定为爽约。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NoShowSweepTask {

    private final EnrollmentOrderMapper orderMapper;
    private final OrderService orderService;

    /** 每 10 分钟扫描一次已结束但仍有待核销订单的活动。 */
    @Scheduled(cron = "0 */10 * * * ?")
    public void sweep() {
        List<EnrollmentOrder> pending = orderMapper.selectList(Wrappers.<EnrollmentOrder>lambdaQuery()
                .select(EnrollmentOrder::getActivityId)
                .eq(EnrollmentOrder::getStatus, EnrollmentOrder.STATUS_PENDING)
                .lt(EnrollmentOrder::getActivityEndTime, LocalDateTime.now())
                .groupBy(EnrollmentOrder::getActivityId));
        if (pending.isEmpty()) {
            return;
        }
        List<Long> activityIds = pending.stream()
                .map(EnrollmentOrder::getActivityId)
                .distinct()
                .collect(Collectors.toList());
        log.info("爽约兜底扫描：发现 {} 个已结束活动存在待核销订单", activityIds.size());
        for (Long activityId : activityIds) {
            try {
                orderService.judgeNoShow(activityId);
            } catch (Exception e) {
                log.error("爽约兜底扫描失败, activityId={}", activityId, e);
            }
        }
    }
}
