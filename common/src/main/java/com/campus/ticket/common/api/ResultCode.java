package com.campus.ticket.common.api;

/**
 * 全局业务返回码。HTTP 状态码统一 200，业务结果由 code 表达，便于小程序端统一处理。
 */
public enum ResultCode {

    SUCCESS(0, "成功"),

    /* ---------- 通用 ---------- */
    PARAM_ERROR(400, "参数校验失败"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "没有操作权限"),
    NOT_FOUND(404, "资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方式不支持"),

    BIZ_ERROR(1000, "业务处理失败"),
    SYSTEM_ERROR(9999, "系统异常，请稍后重试"),

    /* ---------- 用户 ---------- */
    USER_NOT_FOUND(1001, "用户不存在"),
    PASSWORD_ERROR(1002, "用户名或密码错误"),
    USER_DISABLED(1003, "账号已被禁用"),
    USER_EXISTS(1004, "账号已存在"),
    CERT_PENDING(1005, "实名认证审核中，请耐心等待"),
    CERT_REQUIRED(1006, "请先完成实名认证"),
    CERT_AUDIT_STATE_ERROR(1007, "该认证记录不处于待审核状态"),
    ROLE_NOT_ALLOWED(1008, "当前角色无权执行该操作"),

    /* ---------- 活动 ---------- */
    ACTIVITY_NOT_FOUND(2001, "活动不存在"),
    ACTIVITY_NOT_PUBLISHED(2002, "活动未发布或已下架"),
    ACTIVITY_ENDED(2003, "活动已结束"),
    ACTIVITY_STATE_ERROR(2004, "活动当前状态不允许该操作"),
    ACTIVITY_NOT_OWNER(2005, "只能操作自己发布的活动"),
    STOCK_EMPTY(2006, "名额已满"),
    STOCK_INCONSISTENT(2007, "名额数据不一致"),

    /* ---------- 诚信积分 ---------- */
    CREDIT_NOT_ENOUGH(3001, "诚信积分不足"),
    CREDIT_ACCOUNT_NOT_FOUND(3002, "积分账户不存在"),

    /* ---------- 报名 / 票据 ---------- */
    ORDER_NOT_FOUND(4001, "报名记录不存在"),
    ORDER_DUPLICATE(4002, "请勿重复报名"),
    ORDER_STATE_ERROR(4003, "当前报名状态不允许该操作"),
    ORDER_CANCEL_EXPIRED(4004, "已超过取消截止时间（活动开始前 2 小时）"),
    ORDER_NOT_OWNER(4005, "只能操作自己的报名记录"),
    ORDER_NO_SHOW_LIMIT(4006, "该活动已爽约，无法再次报名"),
    TICKET_NOT_FOUND(4007, "票据无效"),
    TICKET_USED(4008, "票据已核销"),
    TICKET_ACTIVITY_MISMATCH(4009, "票据与活动不匹配"),

    /* ---------- 远程 / 限流 ---------- */
    SERVICE_BUSY(5001, "服务繁忙，请稍后重试"),
    REMOTE_ERROR(5002, "远程服务调用失败");

    private final int code;
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
