package com.campus.ticket.gateway.filter;

import com.campus.ticket.common.security.HeaderConst;
import com.campus.ticket.common.security.LoginUser;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/**
 * 身份透传：先抹掉客户端可能伪造的身份头，再依据 JWT 解析结果重新写入。
 * 下游服务只信任这些请求头。
 */
@Component
public class IdentityRelayFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .defaultIfEmpty(new org.springframework.security.authentication.AnonymousAuthenticationToken(
                        "anonymous", "anonymous",
                        Collections.singletonList(() -> "ROLE_ANONYMOUS")))
                .flatMap(authentication -> chain.filter(exchange.mutate().request(rebuild(exchange, authentication)).build()));
    }

    private ServerHttpRequest rebuild(ServerWebExchange exchange, Authentication authentication) {
        Object principal = authentication == null ? null : authentication.getPrincipal();
        // 注意：删除与写入必须在同一个 headers 回调里完成。
        // ServerHttpRequest.Builder#headers 的回调是在 build() 时统一执行的，
        // 如果先 headers(remove) 再 header(set)，最终 remove 会覆盖掉刚写入的身份头。
        return exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(HeaderConst.USER_ID);
                    headers.remove(HeaderConst.USERNAME);
                    headers.remove(HeaderConst.ROLES);
                    if (principal instanceof LoginUser) {
                        LoginUser user = (LoginUser) principal;
                        headers.set(HeaderConst.USER_ID, String.valueOf(user.getUserId()));
                        if (user.getUsername() != null) {
                            headers.set(HeaderConst.USERNAME,
                                    URLEncoder.encode(user.getUsername(), StandardCharsets.UTF_8));
                        }
                        if (user.getRoles() != null && !user.getRoles().isEmpty()) {
                            headers.set(HeaderConst.ROLES, String.join(",", user.getRoles()));
                        }
                    }
                })
                .build();
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
