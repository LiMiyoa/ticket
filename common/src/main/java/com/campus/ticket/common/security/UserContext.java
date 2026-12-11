package com.campus.ticket.common.security;

import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.exception.BizException;

/**
 * 当前请求的登录用户上下文（ThreadLocal），由 RoleAuthInterceptor 写入并在请求结束时清理。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static LoginUser getRequired() {
        LoginUser user = HOLDER.get();
        if (user == null || user.getUserId() == null) {
            throw new BizException(ResultCode.UNAUTHORIZED);
        }
        return user;
    }

    public static Long userId() {
        return getRequired().getUserId();
    }

    public static String username() {
        LoginUser user = get();
        return user == null ? null : user.getUsername();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
