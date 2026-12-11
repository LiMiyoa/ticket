package com.campus.ticket.user.controller;

import com.campus.ticket.common.api.Result;
import com.campus.ticket.common.jwt.JwtProperties;
import com.campus.ticket.user.dto.AccountLoginRequest;
import com.campus.ticket.user.dto.LoginVO;
import com.campus.ticket.user.dto.WxLoginRequest;
import com.campus.ticket.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 登录入口（网关白名单，无需 token）。
 */
@RestController
@RequestMapping("/api/user/login")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final JwtProperties jwtProperties;

    /** 微信小程序登录：wx.login() 拿到 code 后调用。 */
    @PostMapping("/wx")
    public Result<LoginVO> loginByWx(@RequestBody @Valid WxLoginRequest request) {
        return Result.ok(userService.loginByWx(request));
    }

    /** 账号密码登录：用于演示主办方 / 检票员 / 管理员视角。 */
    @PostMapping("/account")
    public Result<LoginVO> loginByAccount(@RequestBody @Valid AccountLoginRequest request) {
        return Result.ok(userService.loginByAccount(request.getUsername(), request.getPassword()));
    }
}
