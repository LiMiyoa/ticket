package com.campus.ticket.activity.controller;

import com.campus.ticket.activity.dto.ActivityCreateRequest;
import com.campus.ticket.activity.dto.ActivityQuery;
import com.campus.ticket.activity.dto.ActivityVO;
import com.campus.ticket.activity.service.ActivityService;
import com.campus.ticket.common.api.PageResult;
import com.campus.ticket.common.api.Result;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.security.RoleEnum;
import org.springframework.security.access.prepost.PreAuthorize;
import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/activity")
@RequiredArgsConstructor
public class ActivityController {

    private final ActivityService activityService;

    /* ==================== 公开接口 ==================== */

    /** 活动列表（网关白名单，无需登录）。 */
    @GetMapping("/list")
    public Result<PageResult<ActivityVO>> list(ActivityQuery query) {
        return Result.ok(activityService.page(query));
    }

    /**
     * 活动详情。
     * <p>Sentinel 热点参数限流：以 activityId 为参数，同一个热门活动被疯狂刷时单独限流，
     * 不影响其他活动的访问。</p>
     */
    @GetMapping("/detail/{id}")
    @SentinelResource(value = "activityDetail", blockHandler = "detailBlocked")
    public Result<ActivityVO> detail(@PathVariable Long id) {
        return Result.ok(activityService.detail(id));
    }

    /** 热点参数被限流时的降级处理。 */
    public Result<ActivityVO> detailBlocked(Long id, BlockException ex) {
        return Result.fail(ResultCode.SERVICE_BUSY, "当前活动访问人数过多，请稍后重试");
    }

    @GetMapping("/categories")
    public Result<List<Map<String, String>>> categories() {
        List<String> categories = Arrays.asList("讲座", "文艺", "体育", "志愿", "竞赛");
        List<Map<String, String>> result = categories.stream().map(c -> {
            Map<String, String> item = new LinkedHashMap<>();
            item.put("code", c);
            item.put("label", c);
            return item;
        }).collect(java.util.stream.Collectors.toList());
        return Result.ok(result);
    }

    /* ==================== 主办方接口 ==================== */

    @PostMapping
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    public Result<Long> create(@RequestBody @Valid ActivityCreateRequest request) {
        return Result.ok(activityService.create(request), "活动已保存为草稿");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    public Result<Void> update(@PathVariable Long id, @RequestBody @Valid ActivityCreateRequest request) {
        activityService.update(id, request);
        return Result.ok(null, "保存成功");
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    public Result<Void> submit(@PathVariable Long id) {
        activityService.submit(id);
        return Result.ok(null, "已提交审核");
    }

    @PostMapping("/{id}/offline")
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    public Result<Void> offline(@PathVariable Long id) {
        activityService.offline(id);
        return Result.ok(null, "活动已下架");
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    public Result<PageResult<ActivityVO>> mine(@RequestParam(defaultValue = "1") long page,
                                               @RequestParam(defaultValue = "10") long size) {
        return Result.ok(activityService.pageMine(page, size));
    }

    /* ==================== 管理员接口 ==================== */

    @GetMapping("/audit/list")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<PageResult<ActivityVO>> pending(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "10") long size) {
        return Result.ok(activityService.pagePending(page, size));
    }

    @PostMapping("/{id}/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> audit(@PathVariable Long id,
                              @RequestParam boolean pass,
                              @RequestParam(required = false) String remark) {
        activityService.audit(id, pass, remark);
        return Result.ok(null, pass ? "审核通过，活动已发布" : "已驳回");
    }
}
