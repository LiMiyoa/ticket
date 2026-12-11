package com.campus.ticket.user.controller;

import com.campus.ticket.common.api.PageResult;
import com.campus.ticket.common.api.Result;
import com.campus.ticket.common.security.RoleEnum;
import org.springframework.security.access.prepost.PreAuthorize;
import com.campus.ticket.user.dto.CertifyRequest;
import com.campus.ticket.user.dto.UserVO;
import com.campus.ticket.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /** 当前登录用户信息。 */
    @GetMapping("/me")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<UserVO> me() {
        return Result.ok(userService.currentUser());
    }

    /** 提交 / 重新提交实名认证。 */
    @PostMapping("/certify")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<Void> certify(@RequestBody @Valid CertifyRequest request) {
        userService.certify(request);
        return Result.ok(null, "已提交，等待管理员审核");
    }

    /** 待审核的实名认证列表（管理员）。 */
    @GetMapping("/certify/list")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<PageResult<UserVO>> pageCertify(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "10") long size) {
        return Result.ok(userService.pageCertify(page, size));
    }

    /** 审核实名认证（管理员）。 */
    @PostMapping("/certify/{userId}/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> audit(@PathVariable Long userId,
                              @RequestParam boolean pass,
                              @RequestParam(required = false) String remark) {
        userService.auditCertify(userId, pass, remark);
        return Result.ok(null, pass ? "审核通过" : "已驳回");
    }

    /** 授予角色（管理员）。 */
    @PostMapping("/{userId}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> grantRole(@PathVariable Long userId, @RequestParam String roleCode) {
        userService.grantRole(userId, roleCode);
        return Result.ok(null, "授权成功");
    }

    @GetMapping("/{userId}")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<UserVO> detail(@PathVariable Long userId) {
        return Result.ok(userService.getUser(userId));
    }

    /** 角色字典，供小程序展示与后台配置。 */
    @GetMapping("/roles/dict")
    @PreAuthorize("hasRole('VIEWER')")
    public Result<List<Map<String, String>>> roleDict() {
        return Result.ok(Arrays.stream(RoleEnum.values())
                .map(r -> {
                    Map<String, String> item = new LinkedHashMap<>();
                    item.put("code", r.getCode());
                    item.put("label", r.getLabel());
                    return item;
                })
                .collect(Collectors.toList()));
    }
}
