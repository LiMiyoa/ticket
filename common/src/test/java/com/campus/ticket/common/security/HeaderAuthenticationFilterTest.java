package com.campus.ticket.common.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.servlet.FilterChain;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关身份头还原为 Spring Security Authentication 的单元测试。
 * <p>这是「服务内方法级鉴权」能够生效的前提：没有 Authentication，
 * {@code @PreAuthorize("hasRole('ADMIN')")} 一定拒绝。</p>
 */
@DisplayName("HeaderAuthenticationFilter 单元测试")
class HeaderAuthenticationFilterTest {

    private final HeaderAuthenticationFilter filter = new HeaderAuthenticationFilter();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        UserContext.clear();
    }

    @Test
    @DisplayName("合法身份头被还原为 Authentication，并带上 ROLE_ 前缀的权限")
    void restoresAuthenticationWithRoles() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HeaderConst.USER_ID, "1001");
        request.addHeader(HeaderConst.USERNAME, "student");
        request.addHeader(HeaderConst.ROLES, "VIEWER,CHECKER");
        MockHttpServletResponse response = new MockHttpServletResponse();

        AtomicReference<Authentication> during = new AtomicReference<>();
        AtomicReference<Long> contextUserId = new AtomicReference<>();
        FilterChain chain = (req, res) -> {
            during.set(SecurityContextHolder.getContext().getAuthentication());
            contextUserId.set(UserContext.userId());
        };

        filter.doFilter(request, response, chain);

        Authentication authentication = during.get();
        assertThat(authentication).isNotNull();
        assertThat(authentication.isAuthenticated()).isTrue();
        LoginUser principal = (LoginUser) authentication.getPrincipal();
        assertThat(principal.getUserId()).isEqualTo(1001L);
        assertThat(principal.getUsername()).isEqualTo("student");
        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_VIEWER", "ROLE_CHECKER");
        assertThat(contextUserId.get()).isEqualTo(1001L);
    }

    @Test
    @DisplayName("用户名按 URL 编码传输，过滤器负责解码（中文昵称/账号）")
    void decodesUsername() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HeaderConst.USER_ID, "7");
        request.addHeader(HeaderConst.USERNAME, "%E5%BC%A0%E5%90%8C%E5%AD%A6");
        request.addHeader(HeaderConst.ROLES, "VIEWER");

        AtomicReference<LoginUser> during = new AtomicReference<>();
        FilterChain chain = (req, res) ->
                during.set((LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal());

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(during.get().getUsername()).isEqualTo("张同学");
    }

    @Test
    @DisplayName("非法 userId 不建立认证，交由 @PreAuthorize 拒绝")
    void invalidUserIdIsIgnored() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HeaderConst.USER_ID, "not-a-number");
        request.addHeader(HeaderConst.ROLES, "ADMIN");

        AtomicReference<Authentication> during = new AtomicReference<>();
        FilterChain chain = (req, res) -> during.set(SecurityContextHolder.getContext().getAuthentication());

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(during.get()).isNull();
    }

    @Test
    @DisplayName("请求结束后清理 SecurityContext 与 UserContext，避免线程池串号")
    void clearsContextAfterRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HeaderConst.USER_ID, "1001");
        request.addHeader(HeaderConst.ROLES, "VIEWER");

        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
        });

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(UserContext.get()).isNull();
    }
}
