package com.campus.ticket.gateway.filter;

import com.campus.ticket.common.security.HeaderConst;
import com.campus.ticket.common.security.LoginUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关身份透传过滤器测试。
 * <p>重点验证两件事：<br>
 * 1）客户端伪造的 X-User-* 请求头必须被删除，不能提权；<br>
 * 2）JWT 解析出的身份必须真正写进转发请求——否则下游服务拿不到身份，
 * 所有 {@code @PreAuthorize} 都会 403。</p>
 */
@DisplayName("IdentityRelayFilter 单元测试")
class IdentityRelayFilterTest {

    private final IdentityRelayFilter filter = new IdentityRelayFilter();

    private static Authentication auth(long userId, String username, String... roles) {
        LoginUser user = new LoginUser();
        user.setUserId(userId);
        user.setUsername(username);
        user.setRoles(List.of(roles));
        List<SimpleGrantedAuthority> authorities = List.of(roles).stream()
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                .collect(Collectors.toList());
        return new UsernamePasswordAuthenticationToken(user, "token", authorities);
    }

    private HttpHeaders forward(Authentication authentication, MockServerWebExchange exchange) {
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        Mono<Void> result = filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        });
        if (authentication != null) {
            result = result.contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication));
        }
        result.block();
        return forwarded.get().getRequest().getHeaders();
    }

    @Test
    @DisplayName("删除客户端伪造的身份头，并以 JWT 身份覆盖")
    void overridesSpoofedHeaders() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("http://localhost/api/order/my")
                        .header(HeaderConst.USER_ID, "999")
                        .header(HeaderConst.USERNAME, "hacker")
                        .header(HeaderConst.ROLES, "ADMIN")
                        .build());

        HttpHeaders headers = forward(auth(1001L, "student", "VIEWER"), exchange);

        assertThat(headers.getFirst(HeaderConst.USER_ID)).isEqualTo("1001");
        assertThat(headers.getFirst(HeaderConst.USERNAME)).isEqualTo("student");
        assertThat(headers.getFirst(HeaderConst.ROLES)).isEqualTo("VIEWER");
        assertThat(headers.get(HeaderConst.ROLES)).hasSize(1);
    }

    @Test
    @DisplayName("用户名进行 URL 编码，避免中文在 HTTP 头中被截断")
    void encodesUsername() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("http://localhost/api/user/me").build());

        HttpHeaders headers = forward(auth(7L, "张同学", "VIEWER"), exchange);

        assertThat(headers.getFirst(HeaderConst.USERNAME))
                .isNotEqualTo("张同学")
                .contains("%E5%BC%A0");
    }

    @Test
    @DisplayName("匿名请求不放行任何身份头")
    void anonymousHasNoIdentity() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("http://localhost/api/activity/list")
                        .header(HeaderConst.USER_ID, "999")
                        .header(HeaderConst.ROLES, "ADMIN")
                        .build());

        HttpHeaders headers = forward(null, exchange);

        assertThat(headers.containsKey(HeaderConst.USER_ID)).isFalse();
        assertThat(headers.containsKey(HeaderConst.ROLES)).isFalse();
        assertThat(headers.containsKey(HeaderConst.USERNAME)).isFalse();
    }

    @Test
    @DisplayName("多角色按逗号拼接，顺序保持稳定")
    void multipleRolesJoined() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("http://localhost/api/order/verify").build());

        HttpHeaders headers = forward(auth(1L, "admin", "VIEWER", "CHECKER", "ADMIN"), exchange);

        assertThat(headers.getFirst(HeaderConst.ROLES)).isEqualTo("VIEWER,CHECKER,ADMIN");
        assertThat(new String(headers.getFirst(HeaderConst.USER_ID).getBytes(StandardCharsets.UTF_8)))
                .isEqualTo("1");
    }
}
