package com.campus.ticket.common.security;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 把网关透传的身份请求头还原成 Spring Security 的 Authentication。
 * <p>有了它，业务代码就可以直接用 {@code @PreAuthorize("hasRole('ADMIN')")} 做方法级鉴权，
 * 不需要自己解析 token，也不需要自己写权限拦截器。</p>
 */
public class HeaderAuthenticationFilter extends OncePerRequestFilter {

    private static final String ROLE_PREFIX = "ROLE_";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String userId = request.getHeader(HeaderConst.USER_ID);
        if (StringUtils.hasText(userId)) {
            try {
                LoginUser user = new LoginUser();
                user.setUserId(Long.valueOf(userId.trim()));
                user.setUsername(decode(request.getHeader(HeaderConst.USERNAME)));
                user.setRoles(parseRoles(request.getHeader(HeaderConst.ROLES)));

                List<GrantedAuthority> authorities = user.getRoles().stream()
                        .map(role -> (GrantedAuthority) new SimpleGrantedAuthority(ROLE_PREFIX + role))
                        .collect(Collectors.toList());

                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(user, null, authorities));
                UserContext.set(user);
            } catch (NumberFormatException ignored) {
                // 非法身份头：当作匿名请求，由 @PreAuthorize 拒绝
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
            UserContext.clear();
        }
    }

    private List<String> parseRoles(String raw) {
        List<String> roles = new ArrayList<>();
        if (!StringUtils.hasText(raw)) {
            return roles;
        }
        for (String role : raw.split(",")) {
            if (StringUtils.hasText(role)) {
                roles.add(role.trim());
            }
        }
        return roles;
    }

    private String decode(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return URLDecoder.decode(raw, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return raw;
        }
    }
}
