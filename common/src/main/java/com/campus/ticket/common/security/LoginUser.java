package com.campus.ticket.common.security;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * 网关解析 JWT 后放入请求头、下游服务还原出来的登录用户。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginUser implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;
    private String username;
    private String nickname;
    private List<String> roles = new ArrayList<>();

    public boolean hasRole(String roleCode) {
        return roles != null && roles.stream().anyMatch(r -> r.equalsIgnoreCase(roleCode));
    }

    public boolean hasAnyRole(Collection<String> roleCodes) {
        if (roles == null || roleCodes == null || roleCodes.isEmpty()) {
            return false;
        }
        for (String code : roleCodes) {
            if (hasRole(code)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasAnyRole(String... roleCodes) {
        return hasAnyRole(Arrays.asList(roleCodes));
    }
}
