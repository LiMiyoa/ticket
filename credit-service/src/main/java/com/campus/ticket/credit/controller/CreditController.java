package com.campus.ticket.credit.controller;

import com.campus.ticket.common.api.PageResult;
import com.campus.ticket.common.api.Result;
import com.campus.ticket.common.security.RoleEnum;
import org.springframework.security.access.prepost.PreAuthorize;
import com.campus.ticket.common.security.UserContext;
import com.campus.ticket.credit.dto.CreditAccountVO;
import com.campus.ticket.credit.entity.CreditLog;
import com.campus.ticket.credit.service.CreditService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/credit")
@RequiredArgsConstructor
public class CreditController {

    private final CreditService creditService;

    /** 我的诚信分。 */
    @GetMapping("/my")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<CreditAccountVO> my() {
        return Result.ok(creditService.account(UserContext.userId()));
    }

    /** 我的积分流水。 */
    @GetMapping("/logs")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<PageResult<CreditLog>> logs(@RequestParam(defaultValue = "1") long page,
                                              @RequestParam(defaultValue = "20") long size) {
        return Result.ok(creditService.logs(UserContext.userId(),
                Math.max(1, page), Math.min(Math.max(1, size), 50)));
    }

    /** 最近 5 条流水，首页展示用。 */
    @GetMapping("/logs/latest")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<List<CreditLog>> latest() {
        return Result.ok(creditService.latestLogs(UserContext.userId(), 5));
    }

    /** 积分规则说明（供小程序展示，登录可见）。 */
    @GetMapping("/rules")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<List<String>> rules() {
        return Result.ok(List.of(
                "初始诚信分 100 分",
                "报名活动扣除 5 分作为履约保证金",
                "按时到场核销，5 分原路返还",
                "活动结束仍未核销视为爽约：保证金不退，并额外扣 5 分",
                "活动开始前 2 小时可取消报名，保证金全额返还",
                "诚信分低于 60 分不能报名热门活动"
        ));
    }
}
