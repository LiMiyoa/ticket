package com.campus.ticket.gateway.security;

import com.campus.ticket.common.jwt.JwtProperties;
import com.campus.ticket.common.jwt.JwtUtil;
import com.campus.ticket.common.security.LoginUser;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.server.authentication.ServerAuthenticationConverter;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 从 Authorization 请求头解析 JWT，转换为已认证的 Authentication。
 * 解析失败返回空 Mono，交给授权规则返回 401。
 */
@Component
public class JwtServerAuthenticationConverter implements ServerAuthenticationConverter {

    private final JwtUtil jwtUtil;
    private final JwtProperties jwtProperties;

    public JwtServerAuthenticationConverter(JwtUtil jwtUtil, JwtProperties jwtProperties) {
        this.jwtUtil = jwtUtil;
        this.jwtProperties = jwtProperties;
    }

    @Override
    public Mono<Authentication> convert(ServerWebExchange exchange) {
        String header = exchange.getRequest().getHeaders().getFirst(jwtProperties.getHeader());
        if (!StringUtils.hasText(header)) {
            header = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        }
        String token = resolveToken(header);
        if (!StringUtils.hasText(token)) {
            return Mono.empty();
        }
        LoginUser user = jwtUtil.parse(token);
        if (user == null || user.getUserId() == null) {
            return Mono.empty();
        }
        return Mono.just(new UsernamePasswordAuthenticationToken(user, token, authorities(user)));
    }

    private String resolveToken(String header) {
        if (!StringUtils.hasText(header)) {
            return null;
        }
        String prefix = jwtProperties.getPrefix();
        if (StringUtils.hasText(prefix) && header.startsWith(prefix)) {
            return header.substring(prefix.length()).trim();
        }
        return header.trim();
    }

    private List<GrantedAuthority> authorities(LoginUser user) {
        if (user.getRoles() == null) {
            return List.of();
        }
        return user.getRoles().stream()
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
                .collect(Collectors.toList());
    }
}
