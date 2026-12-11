package com.campus.ticket.common.security;

/**
 * 网关与下游服务之间传递登录身份的自定义请求头。
 * 网关会先删除客户端伪造的同名请求头，再按 JWT 内容重新写入。
 */
public final class HeaderConst {

    public static final String USER_ID = "X-User-Id";
    public static final String USERNAME = "X-Username";
    public static final String ROLES = "X-User-Roles";
    public static final String TRACE_ID = "X-Trace-Id";

    /** Seata 全局事务 XID 透传头。 */
    public static final String TX_XID = "TX_XID";

    private HeaderConst() {
    }
}
