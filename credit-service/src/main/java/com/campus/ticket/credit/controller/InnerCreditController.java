package com.campus.ticket.credit.controller;

import com.campus.ticket.common.api.Result;
import com.campus.ticket.credit.dto.CreditChangeRequest;
import com.campus.ticket.credit.service.CreditService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 服务间内部接口（网关不路由 /inner/**）。
 */
@RestController
@RequestMapping("/inner/credit")
@RequiredArgsConstructor
public class InnerCreditController {

    private final CreditService creditService;

    @PostMapping("/deduct")
    public Result<Integer> deduct(@RequestBody @Valid CreditChangeRequest request) {
        return Result.ok(creditService.deduct(request));
    }

    @PostMapping("/refund")
    public Result<Integer> refund(@RequestBody @Valid CreditChangeRequest request) {
        return Result.ok(creditService.refund(request));
    }

    @PostMapping("/penalty")
    public Result<Integer> penalty(@RequestBody @Valid CreditChangeRequest request) {
        return Result.ok(creditService.penalty(request));
    }

    @GetMapping("/account/{userId}")
    public Result<Integer> score(@PathVariable Long userId) {
        return Result.ok(creditService.score(userId));
    }
}
