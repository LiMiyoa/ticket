package com.campus.ticket.order.service;

import com.campus.ticket.common.api.Result;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.exception.BizException;
import com.campus.ticket.common.security.LoginUser;
import com.campus.ticket.common.security.UserContext;
import com.campus.ticket.order.client.ActivityClient;
import com.campus.ticket.order.client.CreditClient;
import com.campus.ticket.order.dto.ActivityInfo;
import com.campus.ticket.order.dto.OrderVO;
import com.campus.ticket.order.entity.EnrollmentOrder;
import com.campus.ticket.order.mapper.EnrollmentOrderMapper;
import com.campus.ticket.order.mq.OrderDelayProducer;
import com.campus.ticket.order.util.QrCodeUtil;
import com.campus.ticket.order.util.TicketCodeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 报名编排（锁 / 预扣 / Seata / 延迟消息）的单元测试。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("OrderService 报名编排")
class OrderServiceTest {

    @Mock
    private EnrollmentOrderMapper orderMapper;
    @Mock
    private OrderTxService orderTxService;
    @Mock
    private ActivityClient activityClient;
    @Mock
    private CreditClient creditClient;
    @Mock
    private TicketCodeUtil ticketCodeUtil;
    @Mock
    private QrCodeUtil qrCodeUtil;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private OrderDelayProducer delayProducer;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(orderMapper, orderTxService, activityClient, creditClient,
                ticketCodeUtil, qrCodeUtil, redisTemplate, delayProducer);
        UserContext.set(new LoginUser(7L, "student", "张同学", List.of("VIEWER")));
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    private static ActivityInfo activity(int remaining, boolean hot, int minCredit) {
        ActivityInfo info = new ActivityInfo();
        info.setId(1L);
        info.setTitle("迎新晚会");
        info.setLocation("礼堂");
        info.setStartTime(LocalDateTime.now().plusDays(3));
        info.setEndTime(LocalDateTime.now().plusDays(3).plusHours(2));
        info.setCapacity(200);
        info.setRemaining(remaining);
        info.setIsHot(hot ? 1 : 0);
        info.setMinCredit(minCredit);
        info.setStatus(2);
        info.setOrganizerId(100L);
        return info;
    }

    private static EnrollmentOrder pendingOrder() {
        EnrollmentOrder order = new EnrollmentOrder();
        order.setId(1L);
        order.setOrderNo("EO202501010000001234");
        order.setActivityId(1L);
        order.setUserId(7L);
        order.setStatus(EnrollmentOrder.STATUS_PENDING);
        order.setTicketCode("CTABCDEFGHIJ123456");
        order.setActivityTitle("迎新晚会");
        order.setActivityStartTime(LocalDateTime.now().plusDays(3));
        order.setActivityEndTime(LocalDateTime.now().plusDays(3).plusHours(2));
        order.setActivityLocation("礼堂");
        order.setCreditCost(5);
        return order;
    }

    private void stubLockSuccess() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
    }

    @Test
    @DisplayName("正常报名：预扣名额后进入全局事务，成功后发送两条延迟消息")
    void enrollHappyPath() {
        when(activityClient.get(1L)).thenReturn(Result.ok(activity(10, false, 0)));
        stubLockSuccess();
        when(orderMapper.selectOne(any())).thenReturn(null);
        when(activityClient.preDeduct(1L)).thenReturn(Result.ok(9L));
        when(orderTxService.enroll(any(), eq(7L), org.mockito.ArgumentMatchers.isNull())).thenReturn(pendingOrder());

        OrderVO vo = orderService.enroll(1L);

        assertThat(vo.getId()).isEqualTo(1L);
        assertThat(vo.getStatusText()).isEqualTo("待核销");
        assertThat(vo.getTicketCode()).isEqualTo("CTABCDEFGHIJ123456");
        verify(orderTxService).enroll(any(), eq(7L), org.mockito.ArgumentMatchers.isNull());
        verify(delayProducer).sendRemind(any());
        verify(delayProducer).sendNoShow(any());
    }

    @Test
    @DisplayName("重复报名进行中的活动被唯一索引前拦截（4002），不进入全局事务")
    void enrollRejectsDuplicate() {
        when(activityClient.get(1L)).thenReturn(Result.ok(activity(10, false, 0)));
        stubLockSuccess();
        when(orderMapper.selectOne(any())).thenReturn(pendingOrder());

        assertThatThrownBy(() -> orderService.enroll(1L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_DUPLICATE.getCode());
        verify(orderTxService, never()).enroll(any(), anyLong(), any());
        verify(activityClient, never()).preDeduct(anyLong());
    }

    @Test
    @DisplayName("已爽约的活动不能再次报名（4006）")
    void enrollRejectsNoShow() {
        EnrollmentOrder noShow = pendingOrder();
        noShow.setStatus(EnrollmentOrder.STATUS_NO_SHOW);
        when(activityClient.get(1L)).thenReturn(Result.ok(activity(10, false, 0)));
        stubLockSuccess();
        when(orderMapper.selectOne(any())).thenReturn(noShow);

        assertThatThrownBy(() -> orderService.enroll(1L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_NO_SHOW_LIMIT.getCode());
    }

    @Test
    @DisplayName("热门活动诚信分低于门槛时拒绝（3001），不占用名额")
    void enrollRejectsLowCreditForHotActivity() {
        when(activityClient.get(1L)).thenReturn(Result.ok(activity(10, true, 60)));
        when(creditClient.score(7L)).thenReturn(Result.ok(59));

        assertThatThrownBy(() -> orderService.enroll(1L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.CREDIT_NOT_ENOUGH.getCode());
        verify(activityClient, never()).preDeduct(anyLong());
    }

    @Test
    @DisplayName("Redis 预扣返回 0 时快速失败（名额已满），不开启全局事务")
    void enrollFailsFastWhenRedisStockEmpty() {
        when(activityClient.get(1L)).thenReturn(Result.ok(activity(1, false, 0)));
        stubLockSuccess();
        when(orderMapper.selectOne(any())).thenReturn(null);
        when(activityClient.preDeduct(1L)).thenReturn(Result.ok(0L));

        assertThatThrownBy(() -> orderService.enroll(1L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.STOCK_EMPTY.getCode());
        verify(orderTxService, never()).enroll(any(), anyLong(), any());
    }

    @Test
    @DisplayName("全局事务失败时回补 Redis 名额并释放锁")
    void enrollRestoresRedisWhenTransactionFails() {
        when(activityClient.get(1L)).thenReturn(Result.ok(activity(10, false, 0)));
        stubLockSuccess();
        when(orderMapper.selectOne(any())).thenReturn(null);
        when(activityClient.preDeduct(1L)).thenReturn(Result.ok(9L));
        when(orderTxService.enroll(any(), anyLong(), any()))
                .thenThrow(new BizException(ResultCode.CREDIT_NOT_ENOUGH));

        assertThatThrownBy(() -> orderService.enroll(1L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.CREDIT_NOT_ENOUGH.getCode());
        verify(activityClient).preRestore(1L);
        verify(redisTemplate).execute(any(org.springframework.data.redis.core.script.RedisScript.class),
                any(List.class), any());
    }

    @Test
    @DisplayName("Redis 锁不可用时降级放行，由数据库唯一索引兜底，不阻断报名")
    void enrollDegradesWhenRedisLockFails() {
        when(activityClient.get(1L)).thenReturn(Result.ok(activity(10, false, 0)));
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenThrow(new org.springframework.data.redis.RedisConnectionFailureException("down"));
        when(orderMapper.selectOne(any())).thenReturn(null);
        when(activityClient.preDeduct(1L)).thenReturn(Result.ok(9L));
        when(orderTxService.enroll(any(), anyLong(), any())).thenReturn(pendingOrder());

        OrderVO vo = orderService.enroll(1L);

        assertThat(vo).isNotNull();
        verify(orderTxService).enroll(any(), eq(7L), any());
    }

    @Test
    @DisplayName("主办方统计：签到率按已核销/总数计算，保留一位小数")
    void statsComputesCheckinRate() {
        UserContext.set(new LoginUser(100L, "organizer", "校学生会", List.of("ADMIN")));
        when(orderMapper.selectCount(any())).thenReturn(10L, 4L, 5L, 1L, 0L);

        Map<String, Object> stats = orderService.stats(1L);

        assertThat(stats).containsEntry("total", 10L)
                .containsEntry("pending", 4L)
                .containsEntry("checkedIn", 5L)
                .containsEntry("noShow", 0L)
                .containsEntry("checkinRate", 50.0);
    }

    @Test
    @DisplayName("爽约判定只处理已结束且仍待核销的订单，逐条扣罚")
    void judgeNoShowPenalizesPendingOrders() {
        EnrollmentOrder first = pendingOrder();
        EnrollmentOrder second = pendingOrder();
        second.setId(2L);
        when(orderMapper.selectList(any())).thenReturn(List.of(first, second));
        when(orderMapper.markNoShow(1L)).thenReturn(1);
        when(orderMapper.markNoShow(2L)).thenReturn(1);
        when(creditClient.penalty(any())).thenReturn(Result.ok(98));

        int count = orderService.judgeNoShow(1L);

        assertThat(count).isEqualTo(2);
        verify(creditClient, org.mockito.Mockito.times(2)).penalty(any());
    }

    @Test
    @DisplayName("电子票二维码只允许票主出示，非票主返回 4005")
    void ticketQrCodeRejectsNonOwner() {
        EnrollmentOrder order = pendingOrder();
        order.setUserId(99L);
        when(orderMapper.selectById(1L)).thenReturn(order);

        assertThatThrownBy(() -> orderService.ticketQrCode(1L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ORDER_NOT_OWNER.getCode());
        verify(qrCodeUtil, never()).toBase64Png(anyString(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    @DisplayName("票主可以拿到 base64 PNG 二维码")
    void ticketQrCodeReturnsPng() {
        when(orderMapper.selectById(1L)).thenReturn(pendingOrder());
        when(qrCodeUtil.toBase64Png("CTABCDEFGHIJ123456", 360)).thenReturn("data:image/png;base64,AAA");

        Map<String, String> result = orderService.ticketQrCode(1L);

        assertThat(result).containsEntry("ticketCode", "CTABCDEFGHIJ123456")
                .containsEntry("qrBase64", "data:image/png;base64,AAA");
    }
}
