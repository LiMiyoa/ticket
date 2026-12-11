package com.campus.ticket.order.service;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.ticket.common.api.PageResult;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.constant.RedisKey;
import com.campus.ticket.common.exception.BizException;
import com.campus.ticket.common.security.LoginUser;
import com.campus.ticket.common.security.RoleEnum;
import com.campus.ticket.common.security.UserContext;
import com.campus.ticket.order.client.ActivityClient;
import com.campus.ticket.order.client.CreditClient;
import com.campus.ticket.order.dto.ActivityInfo;
import com.campus.ticket.order.dto.CreditChangeDTO;
import com.campus.ticket.order.dto.OrderVO;
import com.campus.ticket.order.entity.EnrollmentOrder;
import com.campus.ticket.order.mapper.EnrollmentOrderMapper;
import com.campus.ticket.order.mq.OrderDelayProducer;
import com.campus.ticket.order.util.QrCodeUtil;
import com.campus.ticket.order.util.RemoteResults;
import com.campus.ticket.order.util.TicketCodeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 报名业务流程编排：分布式锁、重复报名校验、Redis 预扣、Seata 全局事务、延迟消息。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private static final Duration ENROLL_LOCK_TTL = Duration.ofSeconds(10);
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final EnrollmentOrderMapper orderMapper;
    private final OrderTxService orderTxService;
    private final ActivityClient activityClient;
    private final CreditClient creditClient;
    private final TicketCodeUtil ticketCodeUtil;
    private final QrCodeUtil qrCodeUtil;
    private final StringRedisTemplate redisTemplate;
    private final OrderDelayProducer delayProducer;

    /* ==================== 报名 ==================== */

    /**
     * 报名主流程。
     * <ol>
     *   <li>校验活动状态与诚信分门槛</li>
     *   <li>Redis 分布式锁防重复提交</li>
     *   <li>Redis Lua 预扣名额（快速失败，避免无效的全局事务）</li>
     *   <li>Seata 全局事务：建单 → 扣名额 → 扣积分</li>
     *   <li>发送延迟消息（提醒 + 爽约判定）</li>
     * </ol>
     */
    @SentinelResource(value = "enroll", blockHandler = "enrollBlocked")
    public OrderVO enroll(Long activityId) {
        Long userId = UserContext.userId();
        ActivityInfo activity = RemoteResults.unwrap(activityClient.get(activityId), "查询活动失败");
        checkEnrollable(activity);
        checkCredit(activity, userId);

        String lockKey = RedisKey.enrollLock(activityId, userId);
        String requestId = UUID.randomUUID().toString();
        if (!tryLock(lockKey, requestId)) {
            throw new BizException(ResultCode.SERVICE_BUSY, "报名处理中，请勿重复提交");
        }
        try {
            EnrollmentOrder existing = findOrder(activityId, userId);
            checkExistingOrder(existing);

            long preStock = preDeduct(activityId);
            boolean redisDeducted = preStock > 0;
            if (preStock == 0) {
                throw new BizException(ResultCode.STOCK_EMPTY);
            }

            EnrollmentOrder order;
            try {
                order = orderTxService.enroll(activity, userId, existing);
            } catch (RuntimeException e) {
                if (redisDeducted) {
                    preRestore(activityId);
                }
                throw e;
            }

            delayProducer.sendRemind(order);
            delayProducer.sendNoShow(order);
            log.info("用户 {} 报名活动 {} 成功，orderId={}", userId, activityId, order.getId());
            return toVO(order);
        } finally {
            unlock(lockKey, requestId);
        }
    }

    /** 报名接口被 Sentinel 限流/熔断时的降级。 */
    public OrderVO enrollBlocked(Long activityId, BlockException ex) {
        log.warn("报名接口被 Sentinel 拦截, activityId={}, rule={}", activityId,
                ex == null ? "unknown" : ex.getRule().getResource());
        throw new BizException(ResultCode.SERVICE_BUSY, "报名通道繁忙，请稍后重试");
    }

    /* ==================== 取消 / 核销 ==================== */

    public OrderVO cancel(Long orderId) {
        Long userId = UserContext.userId();
        EnrollmentOrder order = orderTxService.cancel(orderId, userId);
        return toVO(order);
    }

    public Map<String, Object> verify(String ticketCode, Long checkerId) {
        ticketCode = ticketCode == null ? null : ticketCode.replaceAll("\\s+", "").toUpperCase();
        if (!ticketCodeUtil.verify(ticketCode)) {
            throw new BizException(ResultCode.TICKET_NOT_FOUND, "票据码无效，请确认后重试");
        }
        EnrollmentOrder order = orderTxService.verify(ticketCode, checkerId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", order.getId());
        result.put("activityTitle", order.getActivityTitle());
        result.put("activityLocation", order.getActivityLocation());
        result.put("ticketCode", order.getTicketCode());
        result.put("checkedAt", order.getCheckedAt());
        result.put("statusText", statusText(order.getStatus()));
        result.put("message", "核销成功，诚信保证金 5 分已返还");
        return result;
    }

    /* ==================== 爽约判定 ==================== */

    /**
     * 单个订单爽约判定（RabbitMQ 延迟消息触发）。
     * <p>不走 Seata：这是补偿动作，失败可重试，且不涉及多库强一致。</p>
     */
    public void judgeNoShowByOrder(Long orderId) {
        EnrollmentOrder order = orderMapper.selectById(orderId);
        if (order == null || !EnrollmentOrder.STATUS_PENDING.equals(order.getStatus())) {
            return;
        }
        if (order.getActivityEndTime() != null && LocalDateTime.now().isBefore(order.getActivityEndTime())) {
            log.info("活动尚未结束，跳过爽约判定, orderId={}", orderId);
            return;
        }
        int updated = orderMapper.markNoShow(orderId);
        if (updated == 0) {
            return;
        }
        penalty(order);
    }

    /**
     * 批量爽约判定，管理端可手动触发（演示时无需真的等到活动结束）。
     */
    public int judgeNoShow(Long activityId) {
        return judgeNoShow(activityId, false);
    }

    /**
     * 爽约判定。
     *
     * @param force {@code true} 时忽略「活动已结束」条件，用于演示/异常补判；
     *              正常链路必须传 {@code false}，只处理已结束活动
     */
    public int judgeNoShow(Long activityId, boolean force) {
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<EnrollmentOrder> query =
                Wrappers.<EnrollmentOrder>lambdaQuery()
                        .eq(EnrollmentOrder::getActivityId, activityId)
                        .eq(EnrollmentOrder::getStatus, EnrollmentOrder.STATUS_PENDING);
        if (!force) {
            query.lt(EnrollmentOrder::getActivityEndTime, LocalDateTime.now());
        }
        List<EnrollmentOrder> list = orderMapper.selectList(query);
        int count = 0;
        for (EnrollmentOrder order : list) {
            int updated = force ? orderMapper.forceMarkNoShow(order.getId()) : orderMapper.markNoShow(order.getId());
            if (updated > 0) {
                penalty(order);
                count++;
            }
        }
        log.info("活动 {} 爽约判定完成（force={}），处理 {} 条", activityId, force, count);
        return count;
    }

    private void penalty(EnrollmentOrder order) {
        try {
            RemoteResults.unwrap(creditClient.penalty(new CreditChangeDTO(order.getUserId(),
                            EnrollmentOrder.CREDIT_COST, CreditChangeDTO.BIZ_NO_SHOW_PENALTY, order.getId(),
                            "爽约：" + order.getActivityTitle())),
                    "爽约扣分失败");
            log.info("用户 {} 爽约，已扣罚 {} 分, orderId={}", order.getUserId(),
                    EnrollmentOrder.CREDIT_COST, order.getId());
        } catch (Exception e) {
            // 补偿失败：实际项目应投递重试队列，这里记录错误日志便于人工核对
            log.error("爽约扣分失败，需人工处理, orderId={}", order.getId(), e);
        }
    }

    /* ==================== 查询 ==================== */

    public PageResult<OrderVO> pageMy(long page, long size, String status) {
        Long userId = UserContext.userId();
        long current = Math.max(page, 1);
        long pageSize = normalizeSize(size);
        Page<EnrollmentOrder> result = orderMapper.selectPage(new Page<>(current, pageSize),
                Wrappers.<EnrollmentOrder>lambdaQuery()
                        .eq(EnrollmentOrder::getUserId, userId)
                        .eq(StringUtils.hasText(status), EnrollmentOrder::getStatus, status)
                        .orderByDesc(EnrollmentOrder::getId));
        return toPage(result, current, pageSize);
    }

    public OrderVO detail(Long orderId) {
        EnrollmentOrder order = getOrder(orderId);
        LoginUser user = UserContext.getRequired();
        boolean privileged = user.hasRole(RoleEnum.ADMIN.getCode())
                || user.hasRole(RoleEnum.ORGANIZER.getCode())
                || user.hasRole(RoleEnum.CHECKER.getCode());
        if (!order.getUserId().equals(user.getUserId()) && !privileged) {
            throw new BizException(ResultCode.ORDER_NOT_OWNER);
        }
        return toVO(order);
    }

    public PageResult<OrderVO> pageByActivity(Long activityId, long page, long size, String status) {
        checkOrganizer(activityId);
        long current = Math.max(page, 1);
        long pageSize = normalizeSize(size);
        Page<EnrollmentOrder> result = orderMapper.selectPage(new Page<>(current, pageSize),
                Wrappers.<EnrollmentOrder>lambdaQuery()
                        .eq(EnrollmentOrder::getActivityId, activityId)
                        .eq(StringUtils.hasText(status), EnrollmentOrder::getStatus, status)
                        .orderByAsc(EnrollmentOrder::getId));
        return toPage(result, current, pageSize);
    }

    public Map<String, Object> stats(Long activityId) {
        checkOrganizer(activityId);
        long total = count(activityId, null);
        long pending = count(activityId, EnrollmentOrder.STATUS_PENDING);
        long checked = count(activityId, EnrollmentOrder.STATUS_CHECKED);
        long cancelled = count(activityId, EnrollmentOrder.STATUS_CANCELLED);
        long noShow = count(activityId, EnrollmentOrder.STATUS_NO_SHOW);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("activityId", activityId);
        stats.put("total", total);
        stats.put("pending", pending);
        stats.put("checkedIn", checked);
        stats.put("cancelled", cancelled);
        stats.put("noShow", noShow);
        stats.put("checkinRate", total == 0 ? 0 : Math.round(checked * 1000.0 / total) / 10.0);
        return stats;
    }

    /** 票据二维码（base64 PNG，小程序 image 组件可直接渲染）。 */
    public Map<String, String> ticketQrCode(Long orderId) {
        EnrollmentOrder order = getOrder(orderId);
        LoginUser user = UserContext.getRequired();
        if (!order.getUserId().equals(user.getUserId()) && !user.hasRole(RoleEnum.CHECKER.getCode())
                && !user.hasRole(RoleEnum.ADMIN.getCode())) {
            throw new BizException(ResultCode.ORDER_NOT_OWNER);
        }
        if (!EnrollmentOrder.STATUS_PENDING.equals(order.getStatus())) {
            throw new BizException(ResultCode.ORDER_STATE_ERROR, "只有待核销的票据可以出示二维码");
        }
        Map<String, String> result = new LinkedHashMap<>();
        result.put("ticketCode", order.getTicketCode());
        result.put("qrBase64", qrCodeUtil.toBase64Png(order.getTicketCode(), 360));
        return result;
    }

    /* ==================== 内部方法 ==================== */

    private void checkEnrollable(ActivityInfo activity) {
        if (activity.getStatus() == null || activity.getStatus() != 2) {
            throw new BizException(ResultCode.ACTIVITY_NOT_PUBLISHED);
        }
        LocalDateTime now = LocalDateTime.now();
        if (activity.getEndTime() != null && now.isAfter(activity.getEndTime())) {
            throw new BizException(ResultCode.ACTIVITY_ENDED);
        }
        if (activity.getRemaining() != null && activity.getRemaining() <= 0) {
            throw new BizException(ResultCode.STOCK_EMPTY);
        }
    }

    private void checkCredit(ActivityInfo activity, Long userId) {
        boolean hot = activity.getIsHot() != null && activity.getIsHot() == 1;
        if (!hot) {
            return;
        }
        Integer score = RemoteResults.unwrap(creditClient.score(userId), "查询诚信分失败");
        int threshold = activity.getMinCredit() == null ? 60 : activity.getMinCredit();
        if (score != null && score < threshold) {
            throw new BizException(ResultCode.CREDIT_NOT_ENOUGH,
                    "诚信分不足 " + threshold + " 分，无法报名该热门活动");
        }
    }

    private EnrollmentOrder findOrder(Long activityId, Long userId) {
        return orderMapper.selectOne(Wrappers.<EnrollmentOrder>lambdaQuery()
                .eq(EnrollmentOrder::getActivityId, activityId)
                .eq(EnrollmentOrder::getUserId, userId));
    }

    private void checkExistingOrder(EnrollmentOrder existing) {
        if (existing == null) {
            return;
        }
        switch (existing.getStatus()) {
            case EnrollmentOrder.STATUS_PENDING:
                throw new BizException(ResultCode.ORDER_DUPLICATE);
            case EnrollmentOrder.STATUS_CHECKED:
                throw new BizException(ResultCode.ORDER_DUPLICATE, "该活动已核销，请勿重复报名");
            case EnrollmentOrder.STATUS_NO_SHOW:
                throw new BizException(ResultCode.ORDER_NO_SHOW_LIMIT);
            default:
                // CANCELLED：允许重新报名，复用原记录
                break;
        }
    }

    private long preDeduct(Long activityId) {
        try {
            Long remaining = activityClient.preDeduct(activityId).getData();
            return remaining == null ? -1L : remaining;
        } catch (Exception e) {
            log.warn("Redis 预扣调用异常，降级由数据库兜底, activityId={}", activityId);
            return -1L;
        }
    }

    private void preRestore(Long activityId) {
        try {
            activityClient.preRestore(activityId);
        } catch (Exception e) {
            log.warn("Redis 名额回补异常, activityId={}", activityId);
        }
    }

    private void checkOrganizer(Long activityId) {
        LoginUser user = UserContext.getRequired();
        if (user.hasRole(RoleEnum.ADMIN.getCode())) {
            return;
        }
        ActivityInfo activity = RemoteResults.unwrap(activityClient.get(activityId), "查询活动失败");
        if (activity.getOrganizerId() == null || !activity.getOrganizerId().equals(user.getUserId())) {
            throw new BizException(ResultCode.FORBIDDEN, "只能查看自己发布活动的报名数据");
        }
    }

    private EnrollmentOrder getOrder(Long orderId) {
        EnrollmentOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException(ResultCode.ORDER_NOT_FOUND);
        }
        return order;
    }

    private long count(Long activityId, String status) {
        Long count = orderMapper.selectCount(Wrappers.<EnrollmentOrder>lambdaQuery()
                .eq(EnrollmentOrder::getActivityId, activityId)
                .eq(status != null, EnrollmentOrder::getStatus, status));
        return count == null ? 0 : count;
    }

    private boolean tryLock(String key, String value) {
        try {
            Boolean ok = redisTemplate.opsForValue().setIfAbsent(key, value, ENROLL_LOCK_TTL);
            return Boolean.TRUE.equals(ok);
        } catch (Exception e) {
            // Redis 不可用时降级：依赖数据库唯一索引兜底
            log.warn("获取报名分布式锁失败，降级为数据库唯一索引兜底: {}", e.getMessage());
            return true;
        }
    }

    private void unlock(String key, String value) {
        try {
            redisTemplate.execute(UNLOCK_SCRIPT, java.util.Collections.singletonList(key), value);
        } catch (Exception e) {
            log.warn("释放报名锁失败: {}", e.getMessage());
        }
    }

    private long normalizeSize(long size) {
        if (size <= 0) {
            return 10;
        }
        return Math.min(size, 50);
    }

    private PageResult<OrderVO> toPage(Page<EnrollmentOrder> result, long page, long size) {
        List<OrderVO> records = result.getRecords().stream().map(this::toVO).collect(Collectors.toList());
        return PageResult.of(result.getTotal(), page, size, records);
    }

    public OrderVO toVO(EnrollmentOrder order) {
        OrderVO vo = new OrderVO();
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setActivityId(order.getActivityId());
        vo.setUserId(order.getUserId());
        vo.setActivityTitle(order.getActivityTitle());
        vo.setActivityStartTime(order.getActivityStartTime());
        vo.setActivityEndTime(order.getActivityEndTime());
        vo.setActivityLocation(order.getActivityLocation());
        vo.setStatus(order.getStatus());
        vo.setStatusText(statusText(order.getStatus()));
        vo.setTicketCode(order.getTicketCode());
        vo.setCreditCost(order.getCreditCost());
        vo.setCheckedAt(order.getCheckedAt());
        vo.setCancelTime(order.getCancelTime());
        vo.setCreateTime(order.getCreateTime());
        vo.setCancelable(cancelable(order));
        return vo;
    }

    private Boolean cancelable(EnrollmentOrder order) {
        if (!EnrollmentOrder.STATUS_PENDING.equals(order.getStatus())) {
            return false;
        }
        return order.getActivityStartTime() != null
                && LocalDateTime.now().isBefore(order.getActivityStartTime().minusHours(2));
    }

    private String statusText(String status) {
        if (status == null) {
            return "未知";
        }
        switch (status) {
            case EnrollmentOrder.STATUS_PENDING:
                return "待核销";
            case EnrollmentOrder.STATUS_CHECKED:
                return "已核销";
            case EnrollmentOrder.STATUS_CANCELLED:
                return "已取消";
            case EnrollmentOrder.STATUS_NO_SHOW:
                return "已爽约";
            default:
                return "未知";
        }
    }
}
