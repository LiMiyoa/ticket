package com.campus.ticket.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("角色字典")
class RoleEnumTest {

    @Test
    @DisplayName("角色编码大小写不敏感，便于配置与前端传参")
    void ofIsCaseInsensitive() {
        assertThat(RoleEnum.of("viewer")).isEqualTo(RoleEnum.VIEWER);
        assertThat(RoleEnum.of("ORGANIZER")).isEqualTo(RoleEnum.ORGANIZER);
        assertThat(RoleEnum.of("Checker")).isEqualTo(RoleEnum.CHECKER);
    }

    @Test
    @DisplayName("未知角色返回 null，由调用方转成参数错误")
    void unknownRoleReturnsNull() {
        assertThat(RoleEnum.of("SUPER_ADMIN")).isNull();
        assertThat(RoleEnum.of(null)).isNull();
    }
}
