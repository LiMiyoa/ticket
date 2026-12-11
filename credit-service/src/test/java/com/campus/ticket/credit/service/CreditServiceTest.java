package com.campus.ticket.credit.service;

import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.exception.BizException;
import com.campus.ticket.credit.dto.CreditAccountVO;
import com.campus.ticket.credit.dto.CreditChangeRequest;
import com.campus.ticket.credit.entity.CreditAccount;
import com.campus.ticket.credit.entity.CreditLog;
import com.campus.ticket.credit.mapper.CreditAccountMapper;
import com.campus.ticket.credit.mapper.CreditLogMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 诚信积分核心规则单元测试（纯 Mockito，不依赖 MySQL / Redis）。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("CreditService 积分规则")
class CreditServiceTest {

    @Mock
    private CreditAccountMapper accountMapper;
    @Mock
    private CreditLogMapper logMapper;
    @InjectMocks
    private CreditService creditService;

    private static CreditAccount account(long userId, int score) {
        CreditAccount account = new CreditAccount();
        account.setUserId(userId);
        account.setScore(score);
        return account;
    }

    private static CreditChangeRequest request(long userId, int amount, String bizType) {
        CreditChangeRequest request = new CreditChangeRequest();
        request.setUserId(userId);
        request.setAmount(amount);
        request.setBizType(bizType);
        request.setRefOrderId(88L);
        request.setRemark("单元测试");
        return request;
    }

    @Test
    @DisplayName("首次访问自动开户：初始 100 分并记 INIT 流水")
    void createsAccountOnFirstAccess() {
        when(accountMapper.selectById(9L)).thenReturn(null);
        when(accountMapper.insert(any(CreditAccount.class))).thenReturn(1);

        CreditAccountVO vo = creditService.account(9L);

        assertThat(vo.getScore()).isEqualTo(100);
        assertThat(vo.getLevel()).isEqualTo("EXCELLENT");
        assertThat(vo.getHotActivityThreshold()).isEqualTo(60);
        ArgumentCaptor<CreditLog> captor = ArgumentCaptor.forClass(CreditLog.class);
        verify(logMapper).insert(captor.capture());
        assertThat(captor.getValue().getBizType()).isEqualTo(CreditLog.BIZ_INIT);
        assertThat(captor.getValue().getChangeAmount()).isEqualTo(100);
        assertThat(captor.getValue().getBalance()).isEqualTo(100);
    }

    @Test
    @DisplayName("等级按 100/80/60 三档划分，低于 60 标记受限")
    void levelThresholds() {
        when(accountMapper.selectById(1L)).thenReturn(account(1L, 100));
        assertThat(creditService.account(1L).getLevelText()).isEqualTo("优秀");

        when(accountMapper.selectById(2L)).thenReturn(account(2L, 80));
        assertThat(creditService.account(2L).getLevelText()).isEqualTo("良好");

        when(accountMapper.selectById(3L)).thenReturn(account(3L, 60));
        assertThat(creditService.account(3L).getLevelText()).isEqualTo("一般");

        when(accountMapper.selectById(4L)).thenReturn(account(4L, 59));
        CreditAccountVO limited = creditService.account(4L);
        assertThat(limited.getLevel()).isEqualTo("LIMITED");
        assertThat(limited.getLevelText()).contains("受限");
    }

    @Test
    @DisplayName("报名扣 5 分：余额更新为 95，流水记录 -5")
    void deductWritesNegativeLog() {
        when(accountMapper.selectById(1L)).thenReturn(account(1L, 100), account(1L, 95));
        when(accountMapper.deduct(1L, 5)).thenReturn(1);

        Integer score = creditService.deduct(request(1L, 5, CreditLog.BIZ_ENROLL));

        assertThat(score).isEqualTo(95);
        ArgumentCaptor<CreditLog> captor = ArgumentCaptor.forClass(CreditLog.class);
        verify(logMapper).insert(captor.capture());
        assertThat(captor.getValue().getChangeAmount()).isEqualTo(-5);
        assertThat(captor.getValue().getBalance()).isEqualTo(95);
        assertThat(captor.getValue().getRefOrderId()).isEqualTo(88L);
    }

    @Test
    @DisplayName("余额不足时条件更新影响 0 行，抛 3001 且不写流水")
    void deductFailsWhenScoreNotEnough() {
        when(accountMapper.selectById(1L)).thenReturn(account(1L, 4));
        when(accountMapper.deduct(1L, 5)).thenReturn(0);

        assertThatThrownBy(() -> creditService.deduct(request(1L, 5, CreditLog.BIZ_ENROLL)))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getCode())
                        .isEqualTo(ResultCode.CREDIT_NOT_ENOUGH.getCode()));

        verify(logMapper, never()).insert(any(CreditLog.class));
    }

    @Test
    @DisplayName("返还有 200 分上限：流水记录实际入账 1 分而不是请求的 5 分")
    void refundLogsActualDeltaAtCap() {
        when(accountMapper.selectById(1L)).thenReturn(account(1L, 199), account(1L, 200));
        when(accountMapper.add(eq(1L), eq(5), eq(CreditAccount.MAX_SCORE))).thenReturn(1);

        Integer score = creditService.refund(request(1L, 5, CreditLog.BIZ_CANCEL_REFUND));

        assertThat(score).isEqualTo(200);
        ArgumentCaptor<CreditLog> captor = ArgumentCaptor.forClass(CreditLog.class);
        verify(logMapper).insert(captor.capture());
        assertThat(captor.getValue().getChangeAmount()).isEqualTo(1);
        assertThat(captor.getValue().getBalance()).isEqualTo(200);
    }

    @Test
    @DisplayName("爽约扣分最低到 0：流水记录实际扣减 3 分")
    void penaltyLogsActualDeltaAtFloor() {
        when(accountMapper.selectById(1L)).thenReturn(account(1L, 3), account(1L, 0));
        when(accountMapper.penalty(1L, 10)).thenReturn(1);

        Integer score = creditService.penalty(request(1L, 10, CreditLog.BIZ_NO_SHOW_PENALTY));

        assertThat(score).isZero();
        ArgumentCaptor<CreditLog> captor = ArgumentCaptor.forClass(CreditLog.class);
        verify(logMapper).insert(captor.capture());
        assertThat(captor.getValue().getChangeAmount()).isEqualTo(-3);
        assertThat(captor.getValue().getBizType()).isEqualTo(CreditLog.BIZ_NO_SHOW_PENALTY);
    }

    @Test
    @DisplayName("内部查询分值：账户不存在返回 null，不隐式开户")
    void scoreDoesNotCreateAccount() {
        when(accountMapper.selectById(5L)).thenReturn(null);

        assertThat(creditService.score(5L)).isNull();
        verify(accountMapper, never()).insert(any(CreditAccount.class));
    }

    @Test
    @DisplayName("并发开户触发唯一键冲突时回查已有账户，不向外抛异常")
    void duplicateAccountInitFallsBackToSelect() {
        when(accountMapper.selectById(6L)).thenReturn(null, account(6L, 100));
        when(accountMapper.insert(any(CreditAccount.class)))
                .thenThrow(new org.springframework.dao.DuplicateKeyException("uk_user"));

        CreditAccountVO vo = creditService.account(6L);

        assertThat(vo.getScore()).isEqualTo(100);
        verify(logMapper, never()).insert(any(CreditLog.class));
        verify(accountMapper, never()).deduct(anyLong(), anyInt());
    }
}
