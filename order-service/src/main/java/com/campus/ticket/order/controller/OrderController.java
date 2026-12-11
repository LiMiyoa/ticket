package com.campus.ticket.order.controller;

import com.campus.ticket.common.api.PageResult;
import com.campus.ticket.common.api.Result;
import com.campus.ticket.common.security.RoleEnum;
import org.springframework.security.access.prepost.PreAuthorize;
import com.campus.ticket.common.security.UserContext;
import com.campus.ticket.order.dto.EnrollRequest;
import com.campus.ticket.order.dto.OrderVO;
import com.campus.ticket.order.dto.VerifyRequest;
import com.campus.ticket.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.Map;

@RestController
@RequestMapping("/api/order")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    /* ==================== 观众 ==================== */

    /** 报名（Seata 全局事务入口）。 */
    @PostMapping("/enroll")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<OrderVO> enroll(@RequestBody @Valid EnrollRequest request) {
        return Result.ok(orderService.enroll(request.getActivityId()), "报名成功，已扣除 5 分诚信保证金");
    }

    /** 取消报名（活动开始前 2 小时可取消）。 */
    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<OrderVO> cancel(@PathVariable Long id) {
        return Result.ok(orderService.cancel(id), "已取消报名，名额与诚信分已返还");
    }

    /** 我的票夹。 */
    @GetMapping("/my")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<PageResult<OrderVO>> my(@RequestParam(defaultValue = "1") long page,
                                          @RequestParam(defaultValue = "10") long size,
                                          @RequestParam(required = false) String status) {
        return Result.ok(orderService.pageMy(page, size, status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<OrderVO> detail(@PathVariable Long id) {
        return Result.ok(orderService.detail(id));
    }

    /** 电子票二维码（base64 PNG）。 */
    @GetMapping("/{id}/ticket/qrcode")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<Map<String, String>> ticketQrCode(@PathVariable Long id) {
        return Result.ok(orderService.ticketQrCode(id));
    }

    /* ==================== 检票员 ==================== */

    /** 扫码核销（Seata 全局事务，两分支）。 */
    @PostMapping("/verify")
    @PreAuthorize("hasAnyRole('CHECKER','ADMIN')")
    public Result<Map<String, Object>> verify(@RequestBody @Valid VerifyRequest request) {
        return Result.ok(orderService.verify(request.getTicketCode(), UserContext.userId()));
    }

    /* ==================== 主办方 / 管理员 ==================== */

    @GetMapping("/activity/{activityId}")
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    public Result<PageResult<OrderVO>> pageByActivity(@PathVariable Long activityId,
                                                      @RequestParam(defaultValue = "1") long page,
                                                      @RequestParam(defaultValue = "20") long size,
                                                      @RequestParam(required = false) String status) {
        return Result.ok(orderService.pageByActivity(activityId, page, size, status));
    }

    @GetMapping("/activity/{activityId}/stats")
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    public Result<Map<String, Object>> stats(@PathVariable Long activityId) {
        return Result.ok(orderService.stats(activityId));
    }

    /** 手动触发爽约判定（演示用，正常由 RabbitMQ 延迟消息触发）。 */
    @PostMapping("/noshow/judge")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Integer> judgeNoShow(@RequestParam Long activityId,
                                       @RequestParam(defaultValue = "false") boolean force) {
        return Result.ok(orderService.judgeNoShow(activityId, force),
                force ? "已强制判定为爽约" : "爽约判定完成");
    }
}
