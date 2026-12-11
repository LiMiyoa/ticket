package com.campus.ticket.gateway.security;

import com.campus.ticket.common.jwt.JwtProperties;
import com.campus.ticket.common.jwt.JwtUtil;
import com.campus.ticket.common.security.LoginUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.Authentication;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("JwtServerAuthenticationConverter 单元测试")
class JwtServerAuthenticationConverterTest {

    private static final String SECRET = "campus-ticket-platform-jwt-secret-key-for-unit-test-2025";

    private JwtUtil jwtUtil;
    private JwtProperties properties;
    private JwtServerAuthenticationConverter converter;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil(SECRET, 3600, "campus-ticket-platform");
        properties = new JwtProperties();
        properties.setSecret(SECRET);
        converter = new JwtServerAuthenticationConverter(jwtUtil, properties);
    }

    private MockServerWebExchange exchangeWith(String header, String value) {
        return MockServerWebExchange.from(MockServerHttpRequest.get("http://localhost/api/order/my")
                .header(header, value)
                .build());
    }

    @Test
    @DisplayName("Bearer token 被解析为 Authentication，角色带 ROLE_ 前缀")
    void parsesBearerToken() {
        String token = jwtUtil.generate(1001L, "student", "张同学", List.of("VIEWER", "CHECKER"));

        Authentication authentication = converter.convert(exchangeWith(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .block();

        assertThat(authentication).isNotNull();
        LoginUser user = (LoginUser) authentication.getPrincipal();
        assertThat(user.getUserId()).isEqualTo(1001L);
        assertThat(authentication.getAuthorities()).extracting("authority")
                .containsExactly("ROLE_VIEWER", "ROLE_CHECKER");
    }

    @Test
    @DisplayName("不带 Bearer 前缀的裸 token 也兼容")
    void acceptsRawToken() {
        String token = jwtUtil.generate(2L, "student", "张同学", List.of("VIEWER"));

        Authentication authentication = converter.convert(exchangeWith(HttpHeaders.AUTHORIZATION, token)).block();

        assertThat(authentication).isNotNull();
        assertThat(((LoginUser) authentication.getPrincipal()).getUserId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("非法 token 返回空 Mono，由授权规则返回 401")
    void invalidTokenReturnsEmpty() {
        assertThat(converter.convert(exchangeWith(HttpHeaders.AUTHORIZATION, "Bearer bad.token.value")).block())
                .isNull();
    }

    @Test
    @DisplayName("没有 Authorization 头时返回空")
    void missingHeaderReturnsEmpty() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("http://localhost/api/activity/list").build());

        assertThat(converter.convert(exchange).block()).isNull();
    }
}
