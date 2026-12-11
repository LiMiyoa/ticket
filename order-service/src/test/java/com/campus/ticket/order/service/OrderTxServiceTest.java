package com.campus.ticket.order.service;

import com.campus.ticket.common.api.Result;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.exception.BizException;
import com.campus.ticket.order.client.ActivityClient;
import com.campus.ticket.order.client.CreditClient;
import com.campus.ticket.order.dto.ActivityInfo;
import com.campus.ticket.order.dto.CreditChangeDTO;
import com.campus.ticket.order.entity.EnrollmentOrder;
import com.campus.ticket.order.mapper.EnrollmentOrderMapper;
import com.campus.ticket.order.util.TicketCodeUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Seata 三条链路的事务编排单元测试（TM 侧逻辑，远程分支用 Mock 替代）。
 * <p>重点覆盖：分支调用顺序、失败时异常向上抛（触发全局回滚）、状态机幂等与权限边界。</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("OrderTxService 事务编排")
class OrderTxServiceTest {

    @Mock
    private EnrollmentOrderMapper orderMapper;
    @Mock
    private ActivityClient activityClient;
    @Mock
    private CreditClient creditClient;
    @Mock
    private TicketCodeUtil ticketCodeUtil;
    @InjectMocks
    private OrderTxService txService;

    private static ActivityInfo activity(long id, int remaining) {
        ActivityInfo info = new ActivityInfo();
        info.setId(id);
        info.setTitle("迎新晚会");
        info.setLocation("礼堂");
        info.setStartTime(LocalDateTime.now().plusDays(2));
        info.setEndTime(LocalDateTime.now().plusDays(2).plusHours(2));
        info.setCapacity(200);
        info.setRemaining(remaining);
        info.setStatus(2);
        info.setIsHot(1);
        return info;
    }

    private static EnrollmentOrder order(long id, String status, Long userId) {
        EnrollmentOrder order = new EnrollmentOrder();
        order.setId(id);
        order.setOrderNo("EO202501010000001234");
        order.setActivityId(1L);
        order.setUserId(userId);
        order.setStatus(status);
        order.setTicketCode("CTABCDEFGHIJ123456");
        order.setActivityTitle("迎新晚会");
        order.setActivityStartTime(LocalDateTime.now().plusDays(2));
        order.setActivityEndTime(LocalDateTime.now().plusDays(2).plusHours(2));
        order.setActivityLocation("礼堂");
        order.setCreditCost(5);
        return order;
    }

    /* ==================== 链路 1：报名 ==================== */

    @Test
    @DisplayName("首次报名：建单 → 扣名额 → 扣积分，三分支顺序正确")
    void enrollCreatesOrderAndCallsTwoBranches() {
        when(ticketCodeUtil.generate()).thenReturn("CTABCDEFGHIJ123456");
        doAnswer(invocation -> {
            EnrollmentOrder saved = invocation.getArgument(0);
            saved.setId(1L);
            return 1;
        }).when(orderMapper).insert(any(EnrollmentOrder.class));
        when(activityClient.deductStock(1L)).thenReturn(Result.ok(true));
        when(creditClient.deduct(any(CreditChangeDTO.class))).thenReturn(Result.ok(95));

        EnrollmentOrder result = txService.enroll(activity(1L, 10), 7L, null);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getUserId()).isEqualTo(7L);
        assertThat(result.getStatus()).isEqualTo(EnrollmentOrder.STATUS_PENDING);
        assertThat(result.getTicketCode()).isEqualTo("CTABCDEFGHIJ123456");
        assertThat(result.getActivityTitle()).isEqualTo("迎新晚会");
        verify(activityClient).deductStock(1L);
        ArgumentCaptor<CreditChangeDTO> credit = ArgumentCaptor.forClass(CreditChangeDTO.class);
        verify(creditClient).deduct(credit.capture());
        assertThat(credit.getValue().getAmount()).isEqualTo(5);
        assertThat(credit.getValue().getBizType()).isEqualTo(CreditChangeDTO.BIZ_ENROLL);
        assertThat(credit.getValue().getRefOrderId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("重复报名已取消的活动：复用原订单行并刷新票码")
    void enrollReactivatesCancelledOrder() {
        EnrollmentOrder cancelled = order(9L, EnrollmentOrder.STATUS_CANCELLED, 7L);
        when(ticketCodeUtil.generate()).thenReturn("CTZZZZZZZZZZ999999");
        when(orderMapper.reactivate(eq(9L), eq("CTZZZZZZZZZZ999999"), any(), any(), any(), any(), eq(5)))
                .thenReturn(1);
        when(orderMapper.selectById(9L)).thenReturn(cancelled);
        when(activityClient.deductStock(1L)).thenReturn(Result.ok(true));
        when(creditClient.deduct(any())).thenReturn(Result.ok(95));

        txService.enroll(activity(1L, 10), 7L, cancelled);

        verify(orderMapper).reactivate(eq(9L), any(), any(), any(), any(), any(), eq(5));
        verify(orderMapper, never()).insert(any(EnrollmentOrder.class));
    }

    @Test
    @DisplayName("状态在读取后被并发改变，复用订单失败并抛 4003")
    void enrollFailsWhenReactivationLostRace() {
        EnrollmentOrder cancelled = order(9L, EnrollmentOrder.STATUS_CANCELLED, 7L);
        when(ticketCodeUtil.generate()).thenReturn("CTZZZZZZZZZZ999999");
        when(orderMapper.reactivate(anyLong(), any(), any(), any(), any(), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> txService.enroll(activity(1L, 10), 7L, cancelled))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_STATE_ERROR.getCode());
    }

    @Test
    @DisplayName("分支 2 扣名额失败时异常上抛，后续积分分支不再执行（事务回滚）")
    void enrollRollsBackWhenStockDeductFails() {
        when(ticketCodeUtil.generate()).thenReturn("CTABCDEFGHIJ123456");
        doAnswer(invocation -> {
            EnrollmentOrder saved = invocation.getArgument(0);
            saved.setId(1L);
            return 1;
        }).when(orderMapper).insert(any(EnrollmentOrder.class));
        when(activityClient.deductStock(1L)).thenReturn(Result.fail(ResultCode.STOCK_EMPTY));

        assertThatThrownBy(() -> txService.enroll(activity(1L, 0), 7L, null))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.STOCK_EMPTY.getCode());
        verify(creditClient, never()).deduct(any());
    }

    /* ==================== 链路 2：取消 ==================== */

    @Test
    @DisplayName("取消报名：改状态 → 回补名额 → 返还 5 分")
    void cancelRestoresStockAndRefunds() {
        when(orderMapper.selectById(1L)).thenReturn(order(1L, EnrollmentOrder.STATUS_PENDING, 7L));
        when(orderMapper.cancel(eq(1L), any(LocalDateTime.class))).thenReturn(1);
        when(activityClient.restoreStock(1L)).thenReturn(Result.ok(true));
        when(creditClient.refund(any())).thenReturn(Result.ok(100));

        EnrollmentOrder result = txService.cancel(1L, 7L);

        assertThat(result.getStatus()).isEqualTo(EnrollmentOrder.STATUS_CANCELLED);
        verify(activityClient).restoreStock(1L);
        ArgumentCaptor<CreditChangeDTO> credit = ArgumentCaptor.forClass(CreditChangeDTO.class);
        verify(creditClient).refund(credit.capture());
        assertThat(credit.getValue().getBizType()).isEqualTo(CreditChangeDTO.BIZ_CANCEL_REFUND);
        assertThat(credit.getValue().getAmount()).isEqualTo(5);
    }

    @Test
    @DisplayName("只能取消自己的报名（4005）")
    void cancelRejectsNonOwner() {
        when(orderMapper.selectById(1L)).thenReturn(order(1L, EnrollmentOrder.STATUS_PENDING, 7L));

        assertThatThrownBy(() -> txService.cancel(1L, 8L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_NOT_OWNER.getCode());
        verify(orderMapper, never()).cancel(anyLong(), any());
    }

    @Test
    @DisplayName("活动开始前 2 小时内不可取消（4004）")
    void cancelRejectsAfterDeadline() {
        EnrollmentOrder pending = order(1L, EnrollmentOrder.STATUS_PENDING, 7L);
        pending.setActivityStartTime(LocalDateTime.now().plusHours(1));
        when(orderMapper.selectById(1L)).thenReturn(pending);

        assertThatThrownBy(() -> txService.cancel(1L, 7L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_CANCEL_EXPIRED.getCode());
    }

    @Test
    @DisplayName("已核销/已取消/已爽约的订单不能再次取消（4003）")
    void cancelRejectsWrongState() {
        when(orderMapper.selectById(2L)).thenReturn(order(2L, EnrollmentOrder.STATUS_CHECKED, 7L));

        assertThatThrownBy(() -> txService.cancel(2L, 7L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_STATE_ERROR.getCode());
    }

    /* ==================== 链路 3：核销 ==================== */

    @Test
    @DisplayName("核销成功：状态改为已核销并返还 5 分，记录核销员")
    void verifyChecksInAndRefunds() {
        when(orderMapper.selectOne(any())).thenReturn(order(3L, EnrollmentOrder.STATUS_PENDING, 7L));
        when(orderMapper.checkIn(eq(3L), any(LocalDateTime.class), eq(66L))).thenReturn(1);
        when(creditClient.refund(any())).thenReturn(Result.ok(100));

        EnrollmentOrder result = txService.verify("CTABCDEFGHIJ123456", 66L);

        assertThat(result.getStatus()).isEqualTo(EnrollmentOrder.STATUS_CHECKED);
        assertThat(result.getCheckinBy()).isEqualTo(66L);
        ArgumentCaptor<CreditChangeDTO> credit = ArgumentCaptor.forClass(CreditChangeDTO.class);
        verify(creditClient).refund(credit.capture());
        assertThat(credit.getValue().getBizType()).isEqualTo(CreditChangeDTO.BIZ_CHECKIN_REFUND);
    }

    @Test
    @DisplayName("并发扫码时条件更新影响 0 行，第二次核销被拒绝（4008）")
    void verifyRejectsDuplicateScan() {
        when(orderMapper.selectOne(any())).thenReturn(order(3L, EnrollmentOrder.STATUS_PENDING, 7L));
        when(orderMapper.checkIn(anyLong(), any(), anyLong())).thenReturn(0);

        assertThatThrownBy(() -> txService.verify("CTABCDEFGHIJ123456", 66L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.TICKET_USED.getCode());
    }

    @Test
    @DisplayName("已核销的票再次扫码直接拒绝（4008），不再访问积分服务")
    void verifyRejectsAlreadyChecked() {
        when(orderMapper.selectOne(any())).thenReturn(order(3L, EnrollmentOrder.STATUS_CHECKED, 7L));

        assertThatThrownBy(() -> txService.verify("CTABCDEFGHIJ123456", 66L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.TICKET_USED.getCode());
        verify(creditClient, never()).refund(any());
    }

    @Test
    @DisplayName("已取消/已爽约的票不能核销（4003）")
    void verifyRejectsCancelledAndNoShow() {
        when(orderMapper.selectOne(any())).thenReturn(order(4L, EnrollmentOrder.STATUS_CANCELLED, 7L));
        assertThatThrownBy(() -> txService.verify("CTABCDEFGHIJ123456", 66L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_STATE_ERROR.getCode());

        when(orderMapper.selectOne(any())).thenReturn(order(5L, EnrollmentOrder.STATUS_NO_SHOW, 7L));
        assertThatThrownBy(() -> txService.verify("CTABCDEFGHIJ123456", 66L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_STATE_ERROR.getCode());
    }

    @Test
    @DisplayName("活动结束后不能核销（2003）")
    void verifyRejectsEndedActivity() {
        EnrollmentOrder ended = order(6L, EnrollmentOrder.STATUS_PENDING, 7L);
        ended.setActivityEndTime(LocalDateTime.now().minusMinutes(1));
        when(orderMapper.selectOne(any())).thenReturn(ended);

        assertThatThrownBy(() -> txService.verify("CTABCDEFGHIJ123456", 66L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ACTIVITY_ENDED.getCode());
    }

    @Test
    @DisplayName("票号不存在返回 4007")
    void verifyRejectsUnknownTicket() {
        when(orderMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> txService.verify("CTABCDEFGHIJ123456", 66L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.TICKET_NOT_FOUND.getCode());
    }
}
