package com.campus.ticket.common.security;

/**
 * 平台角色。VIEWER 为所有登录用户的默认角色，其余为扩展角色。
 */
public enum RoleEnum {

    VIEWER("VIEWER", "学生观众"),
    ORGANIZER("ORGANIZER", "活动主办方"),
    CHECKER("CHECKER", "检票员"),
    ADMIN("ADMIN", "系统管理员");

    private final String code;
    private final String label;

    RoleEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static RoleEnum of(String code) {
        for (RoleEnum role : values()) {
            if (role.code.equalsIgnoreCase(code)) {
                return role;
            }
        }
        return null;
    }
}
