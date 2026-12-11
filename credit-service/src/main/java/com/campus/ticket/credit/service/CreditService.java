package com.campus.ticket.credit.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.ticket.common.api.PageResult;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.exception.BizException;
import com.campus.ticket.credit.dto.CreditAccountVO;
import com.campus.ticket.credit.dto.CreditChangeRequest;
import com.campus.ticket.credit.entity.CreditAccount;
import com.campus.ticket.credit.entity.CreditLog;
import com.campus.ticket.credit.mapper.CreditAccountMapper;
import com.campus.ticket.credit.mapper.CreditLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class CreditService {

    /** 低于该分值不能报名热门活动。 */
    public static final int HOT_ACTIVITY_THRESHOLD = 60;

    private final CreditAccountMapper accountMapper;
    private final CreditLogMapper logMapper;

    /* ==================== 查询 ==================== */

    public CreditAccountVO account(Long userId) {
        CreditAccount account = ensureAccount(userId);
        CreditAccountVO vo = new CreditAccountVO();
        vo.setUserId(userId);
        vo.setScore(account.getScore());
        vo.setHotActivityThreshold(HOT_ACTIVITY_THRESHOLD);
        fillLevel(vo);
        return vo;
    }

    public PageResult<CreditLog> logs(Long userId, long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = size <= 0 ? 10 : Math.min(size, 50);
        Page<CreditLog> result = logMapper.selectPage(new Page<>(current, pageSize),
                Wrappers.<CreditLog>lambdaQuery()
                        .eq(CreditLog::getUserId, userId)
                        .orderByDesc(CreditLog::getId));
        return PageResult.of(result.getTotal(), current, pageSize, result.getRecords());
    }

    /* ==================== 积分变动（Seata 分支） ==================== */

    /**
     * 扣减积分：报名时扣除履约保证金。积分不足直接抛异常 → 全局事务回滚。
     */
    @Transactional(rollbackFor = Exception.class)
    public Integer deduct(CreditChangeRequest request) {
        CreditAccount before = ensureAccount(request.getUserId());
        int updated = accountMapper.deduct(request.getUserId(), request.getAmount());
        if (updated == 0) {
            throw new BizException(ResultCode.CREDIT_NOT_ENOUGH,
                    "诚信积分不足，当前需要 " + request.getAmount() + " 分");
        }
        CreditAccount account = accountMapper.selectById(request.getUserId());
        int delta = account.getScore() - before.getScore();
        writeLog(request.getUserId(), delta, account.getScore(),
                request.getBizType(), request.getRefOrderId(), request.getRemark());
        log.info("用户 {} 扣减 {} 分，余额 {}，业务 {}",
                request.getUserId(), request.getAmount(), account.getScore(), request.getBizType());
        return account.getScore();
    }

    /**
     * 返还积分：取消报名 / 现场核销。
     * <p>余额有 200 分上限，流水记录的是「实际入账」而不是「请求值」，
     * 否则对账时会出现流水之和 != 余额。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public Integer refund(CreditChangeRequest request) {
        CreditAccount before = ensureAccount(request.getUserId());
        accountMapper.add(request.getUserId(), request.getAmount(), CreditAccount.MAX_SCORE);
        CreditAccount account = accountMapper.selectById(request.getUserId());
        int delta = account.getScore() - before.getScore();
        writeLog(request.getUserId(), delta, account.getScore(),
                request.getBizType(), request.getRefOrderId(), request.getRemark());
        log.info("用户 {} 返还 {} 分（实际入账 {}），余额 {}，业务 {}",
                request.getUserId(), request.getAmount(), delta, account.getScore(), request.getBizType());
        return account.getScore();
    }

    /**
     * 爽约扣分：不返还保证金，额外扣罚，最低扣到 0 分。
     */
    @Transactional(rollbackFor = Exception.class)
    public Integer penalty(CreditChangeRequest request) {
        CreditAccount before = ensureAccount(request.getUserId());
        accountMapper.penalty(request.getUserId(), request.getAmount());
        CreditAccount account = accountMapper.selectById(request.getUserId());
        int delta = account.getScore() - before.getScore();
        writeLog(request.getUserId(), delta, account.getScore(),
                CreditLog.BIZ_NO_SHOW_PENALTY, request.getRefOrderId(), request.getRemark());
        log.info("用户 {} 爽约扣罚 {} 分（实际扣减 {}），余额 {}",
                request.getUserId(), request.getAmount(), -delta, account.getScore());
        return account.getScore();
    }

    /* ==================== 内部方法 ==================== */

    /**
     * 账户懒初始化：首次访问时创建并赠送 100 初始分。
     */
    private CreditAccount ensureAccount(Long userId) {
        CreditAccount account = accountMapper.selectById(userId);
        if (account != null) {
            return account;
        }
        CreditAccount created = new CreditAccount();
        created.setUserId(userId);
        created.setScore(CreditAccount.INIT_SCORE);
        try {
            accountMapper.insert(created);
            writeLog(userId, CreditAccount.INIT_SCORE, CreditAccount.INIT_SCORE,
                    CreditLog.BIZ_INIT, null, "初始诚信分");
            log.info("初始化积分账户，userId={}, score={}", userId, CreditAccount.INIT_SCORE);
            return created;
        } catch (DuplicateKeyException e) {
            // 并发初始化，重查即可
            return accountMapper.selectById(userId);
        }
    }

    private void writeLog(Long userId, int change, int balance, String bizType, Long refOrderId, String remark) {
        CreditLog logEntity = new CreditLog();
        logEntity.setUserId(userId);
        logEntity.setChangeAmount(change);
        logEntity.setBalance(balance);
        logEntity.setBizType(bizType);
        logEntity.setRefOrderId(refOrderId);
        logEntity.setRemark(remark);
        logMapper.insert(logEntity);
    }

    private void fillLevel(CreditAccountVO vo) {
        int score = vo.getScore() == null ? 0 : vo.getScore();
        if (score >= 100) {
            vo.setLevel("EXCELLENT");
            vo.setLevelText("优秀");
        } else if (score >= 80) {
            vo.setLevel("GOOD");
            vo.setLevelText("良好");
        } else if (score >= HOT_ACTIVITY_THRESHOLD) {
            vo.setLevel("NORMAL");
            vo.setLevelText("一般");
        } else {
            vo.setLevel("LIMITED");
            vo.setLevelText("受限（不可报名热门活动）");
        }
    }

    /** 供内部调用：仅查询分值。 */
    public Integer score(Long userId) {
        CreditAccount account = accountMapper.selectById(userId);
        return account == null ? null : account.getScore();
    }

    public List<CreditLog> latestLogs(Long userId, int limit) {
        return logMapper.selectList(Wrappers.<CreditLog>lambdaQuery()
                .eq(CreditLog::getUserId, userId)
                .orderByDesc(CreditLog::getId)
                .last("LIMIT " + Math.max(1, Math.min(limit, 50))));
    }
}
