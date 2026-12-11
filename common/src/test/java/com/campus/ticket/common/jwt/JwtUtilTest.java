package com.campus.ticket.common.jwt;

import com.campus.ticket.common.security.LoginUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JWT 工具的离线单元测试：不依赖 Spring 容器与任何中间件。
 * <p>覆盖签发/解析闭环、角色还原、签名篡改、签发方校验、过期时间五类场景。</p>
 */
@DisplayName("JwtUtil 单元测试")
class JwtUtilTest {

    private static final String SECRET = "campus-ticket-platform-jwt-secret-key-for-unit-test-2025";
    private static final String ISSUER = "campus-ticket-platform";

    private JwtUtil util() {
        return new JwtUtil(SECRET, 3600, ISSUER);
    }

    @Test
    @DisplayName("签发的 token 能被解析，且用户信息与角色完整还原")
    void generateAndParseRoundTrip() {
        JwtUtil jwtUtil = util();
        List<String> roles = Arrays.asList("VIEWER", "ORGANIZER");

        String token = jwtUtil.generate(1001L, "student", "张同学", roles);
        LoginUser user = jwtUtil.parse(token);

        assertThat(token).isNotBlank();
        assertThat(token.split("\\.")).hasSize(3);
        assertThat(user).isNotNull();
        assertThat(user.getUserId()).isEqualTo(1001L);
        assertThat(user.getUsername()).isEqualTo("student");
        assertThat(user.getNickname()).isEqualTo("张同学");
        assertThat(user.getRoles()).containsExactly("VIEWER", "ORGANIZER");
        assertThat(jwtUtil.getExpireSeconds()).isEqualTo(3600);
    }

    @Test
    @DisplayName("角色为空时解析出空集合而不是 null")
    void nullRolesBecomeEmptyList() {
        LoginUser user = util().parse(util().generate(2L, "wx_user", null, null));

        assertThat(user).isNotNull();
        assertThat(user.getRoles()).isNotNull().isEmpty();
    }

    @Test
    @DisplayName("篡改签名或载荷后解析失败，返回 null")
    void tamperedTokenIsRejected() {
        JwtUtil jwtUtil = util();
        String token = jwtUtil.generate(1L, "student", "张同学", List.of("VIEWER"));

        String tamperedSignature = token.substring(0, token.length() - 2) + "xx";
        String tamperedPayload = token.replaceFirst("\\.[^.]+\\.", ".eyJzdWIiOiI5OTk5In0.");

        assertThat(jwtUtil.parse(tamperedSignature)).isNull();
        assertThat(jwtUtil.parse(tamperedPayload)).isNull();
    }

    @Test
    @DisplayName("签发方不一致的 token 不被接受")
    void wrongIssuerIsRejected() {
        JwtUtil otherIssuer = new JwtUtil(SECRET, 3600, "another-issuer");
        String token = otherIssuer.generate(1L, "student", "张同学", List.of("VIEWER"));

        assertThat(util().parse(token)).isNull();
    }

    @Test
    @DisplayName("过期 token 不被接受")
    void expiredTokenIsRejected() {
        JwtUtil expired = new JwtUtil(SECRET, -60, ISSUER);
        String token = expired.generate(1L, "student", "张同学", List.of("VIEWER"));

        assertThat(util().parse(token)).isNull();
    }

    @Test
    @DisplayName("空串、null、随意字符串都安全返回 null")
    void illegalInputReturnsNull() {
        JwtUtil jwtUtil = util();

        assertThat(jwtUtil.parse(null)).isNull();
        assertThat(jwtUtil.parse("")).isNull();
        assertThat(jwtUtil.parse("not-a-jwt")).isNull();
    }
}
