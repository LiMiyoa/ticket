package com.campus.ticket.order.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.exception.BizException;
import com.campus.ticket.order.client.ActivityClient;
import com.campus.ticket.order.client.CreditClient;
import com.campus.ticket.order.dto.ActivityInfo;
import com.campus.ticket.order.dto.CreditChangeDTO;
import com.campus.ticket.order.entity.EnrollmentOrder;
import com.campus.ticket.order.mapper.EnrollmentOrderMapper;
import com.campus.ticket.order.util.RemoteResults;
import com.campus.ticket.order.util.TicketCodeUtil;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Seata AT 全局事务的服务端实现（TM 角色）。
 * <p>三条链路：报名（order → activity → credit，三分支）、取消（三分支）、核销（两分支）。</p>
 * <p>注意：这些方法必须是 public 且由外部 Bean 调用，Spring AOP 才会生效。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderTxService {

    private static final DateTimeFormatter ORDER_NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final EnrollmentOrderMapper orderMapper;
    private final ActivityClient activityClient;
    private final CreditClient creditClient;
    private final TicketCodeUtil ticketCodeUtil;

    /* ==================== 链路 1：报名（三分支） ==================== */

    @GlobalTransactional(name = "campus-enroll-tx", rollbackFor = Exception.class, timeoutMills = 60000)
    @Transactional(rollbackFor = Exception.class)
    public EnrollmentOrder enroll(ActivityInfo activity, Long userId, EnrollmentOrder existing) {
        EnrollmentOrder order;
        if (existing == null) {
            order = new EnrollmentOrder();
            order.setOrderNo(generateOrderNo());
            order.setActivityId(activity.getId());
            order.setUserId(userId);
            order.setStatus(EnrollmentOrder.STATUS_PENDING);
            order.setTicketCode(ticketCodeUtil.generate());
            order.setCreditCost(EnrollmentOrder.CREDIT_COST);
            fillSnapshot(order, activity);
            orderMapper.insert(order);
            log.info("分支 1/3：报名订单已创建, orderId={}", order.getId());
        } else {
            int updated = orderMapper.reactivate(existing.getId(), ticketCodeUtil.generate(), activity.getTitle(),
                    activity.getStartTime(), activity.getEndTime(), activity.getLocation(),
                    EnrollmentOrder.CREDIT_COST);
            if (updated == 0) {
                throw new BizException(ResultCode.ORDER_STATE_ERROR, "报名状态已变化，请刷新后重试");
            }
            order = orderMapper.selectById(existing.getId());
            log.info("分支 1/3：复用已取消的报名记录, orderId={}", order.getId());
        }

        // 分支 2：活动服务扣减名额（本地条件更新，超出名额则回滚）
        RemoteResults.unwrap(activityClient.deductStock(activity.getId()), "扣减名额失败");
        log.info("分支 2/3：名额扣减成功, activityId={}", activity.getId());

        // 分支 3：积分服务扣减履约保证金
        RemoteResults.unwrap(creditClient.deduct(creditChange(userId, EnrollmentOrder.CREDIT_COST,
                CreditChangeDTO.BIZ_ENROLL, order.getId(), "报名《" + activity.getTitle() + "》")), "扣减诚信积分失败");
        log.info("分支 3/3：诚信积分已扣减 5 分, userId={}", userId);

        return order;
    }

    /* ==================== 链路 2：取消报名（三分支） ==================== */

    @GlobalTransactional(name = "campus-cancel-tx", rollbackFor = Exception.class, timeoutMills = 60000)
    @Transactional(rollbackFor = Exception.class)
    public EnrollmentOrder cancel(Long orderId, Long userId) {
        EnrollmentOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException(ResultCode.ORDER_NOT_FOUND);
        }
        if (!order.getUserId().equals(userId)) {
            throw new BizException(ResultCode.ORDER_NOT_OWNER);
        }
        if (!EnrollmentOrder.STATUS_PENDING.equals(order.getStatus())) {
            throw new BizException(ResultCode.ORDER_STATE_ERROR, "只有待核销的报名可以取消");
        }
        LocalDateTime deadline = order.getActivityStartTime().minusHours(2);
        if (LocalDateTime.now().isAfter(deadline)) {
            throw new BizException(ResultCode.ORDER_CANCEL_EXPIRED);
        }

        int updated = orderMapper.cancel(orderId, LocalDateTime.now());
        if (updated == 0) {
            throw new BizException(ResultCode.ORDER_STATE_ERROR);
        }
        log.info("分支 1/3：报名状态置为已取消, orderId={}", orderId);

        RemoteResults.unwrap(activityClient.restoreStock(order.getActivityId()), "回补名额失败");
        log.info("分支 2/3：名额已回补, activityId={}", order.getActivityId());

        RemoteResults.unwrap(creditClient.refund(creditChange(userId, EnrollmentOrder.CREDIT_COST,
                CreditChangeDTO.BIZ_CANCEL_REFUND, orderId, "取消报名返还保证金")), "返还诚信积分失败");
        log.info("分支 3/3：诚信积分已返还, userId={}", userId);

        order.setStatus(EnrollmentOrder.STATUS_CANCELLED);
        order.setCancelTime(LocalDateTime.now());
        return order;
    }

    /* ==================== 链路 3：现场核销（两分支） ==================== */

    @GlobalTransactional(name = "campus-verify-tx", rollbackFor = Exception.class, timeoutMills = 60000)
    @Transactional(rollbackFor = Exception.class)
    public EnrollmentOrder verify(String ticketCode, Long checkerId) {
        EnrollmentOrder order = orderMapper.selectOne(Wrappers.<EnrollmentOrder>lambdaQuery()
                .eq(EnrollmentOrder::getTicketCode, ticketCode));
        if (order == null) {
            throw new BizException(ResultCode.TICKET_NOT_FOUND);
        }
        if (EnrollmentOrder.STATUS_CHECKED.equals(order.getStatus())) {
            throw new BizException(ResultCode.TICKET_USED);
        }
        if (EnrollmentOrder.STATUS_CANCELLED.equals(order.getStatus())) {
            throw new BizException(ResultCode.ORDER_STATE_ERROR, "该票据已取消报名");
        }
        if (EnrollmentOrder.STATUS_NO_SHOW.equals(order.getStatus())) {
            throw new BizException(ResultCode.ORDER_STATE_ERROR, "该票据已判定为爽约");
        }
        if (order.getActivityEndTime() != null && LocalDateTime.now().isAfter(order.getActivityEndTime())) {
            throw new BizException(ResultCode.ACTIVITY_ENDED, "活动已结束，无法核销");
        }

        LocalDateTime now = LocalDateTime.now();
        int updated = orderMapper.checkIn(order.getId(), now, checkerId);
        if (updated == 0) {
            throw new BizException(ResultCode.TICKET_USED, "票据已被核销，请勿重复扫码");
        }
        log.info("分支 1/2：票据核销成功, orderId={}, checker={}", order.getId(), checkerId);

        RemoteResults.unwrap(creditClient.refund(creditChange(order.getUserId(), EnrollmentOrder.CREDIT_COST,
                CreditChangeDTO.BIZ_CHECKIN_REFUND, order.getId(), "现场核销返还保证金")), "返还诚信积分失败");
        log.info("分支 2/2：诚信积分已返还, userId={}", order.getUserId());

        order.setStatus(EnrollmentOrder.STATUS_CHECKED);
        order.setCheckedAt(now);
        order.setCheckinBy(checkerId);
        return order;
    }

    /* ==================== 工具 ==================== */

    private void fillSnapshot(EnrollmentOrder order, ActivityInfo activity) {
        order.setActivityTitle(activity.getTitle());
        order.setActivityStartTime(activity.getStartTime());
        order.setActivityEndTime(activity.getEndTime());
        order.setActivityLocation(activity.getLocation());
    }

    private CreditChangeDTO creditChange(Long userId, int amount, String bizType, Long orderId, String remark) {
        return new CreditChangeDTO(userId, amount, bizType, orderId, remark);
    }

    private String generateOrderNo() {
        return "EO" + LocalDateTime.now().format(ORDER_NO_FORMATTER)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }
}
