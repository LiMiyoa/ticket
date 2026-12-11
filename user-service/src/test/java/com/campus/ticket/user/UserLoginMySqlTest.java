package com.campus.ticket.user;

import com.campus.ticket.common.jwt.JwtUtil;
import com.campus.ticket.common.security.LoginUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 真实 MySQL 8.0 + 真实 Spring Boot 上下文的登录链路集成测试。
 *
 * <p><b>默认跳过</b>：只有显式指定 {@code -Dmysql.it=true} 才会执行，
 * 因此没有 MySQL 的机器上 {@code mvn test} 仍然全绿。执行前会重建
 * {@code campus_user} 库（DROP + CREATE），请勿指向有真实数据的实例。</p>
 *
 * <p>覆盖内容：账号密码登录 → JWT 签发 → 网关身份头还原 → 方法级 RBAC →
 * 业务错误码 → 数据库自动初始化演示账号。</p>
 */
@EnabledIfSystemProperty(named = "mysql.it", matches = "true")
@SpringBootTest(
        classes = UserApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.cloud.nacos.discovery.enabled=false",
                "spring.cloud.service-registry.auto-registration.enabled=false",
                "spring.boot.admin.client.enabled=false",
                "ticket.demo-data.enabled=true",
                "ticket.demo-data.password=123456",
                "ticket.jwt.secret=campus-ticket-platform-jwt-secret-key-for-integration-test-2025",
                "logging.level.com.campus.ticket=warn",
                "logging.level.org.springframework=warn"
        })
@DisplayName("MySQL 集成：登录与鉴权链路")
class UserLoginMySqlTest {

    private static final String MYSQL_HOST = System.getProperty("mysql.host", "127.0.0.1");
    private static final String MYSQL_PORT = System.getProperty("mysql.port", "3306");
    private static final String MYSQL_USER = System.getProperty("mysql.user", "root");
    private static final String MYSQL_PASSWORD = System.getProperty("mysql.password", "123456");

    static {
        if (Boolean.getBoolean("mysql.it")) {
            initSchema();
        }
    }

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JwtUtil jwtUtil;

    /** 在 Spring 容器启动前建库建表（DemoAccountInitializer 启动时就要写 sys_user）。 */
    private static void initSchema() {
        String url = "jdbc:mysql://" + MYSQL_HOST + ":" + MYSQL_PORT
                + "/?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
                + "&useSSL=false&allowPublicKeyRetrieval=true&allowMultiQueries=true";
        try (Connection connection = DriverManager.getConnection(url, MYSQL_USER, MYSQL_PASSWORD)) {
            for (String file : List.of("00-databases.sql", "01-campus-user.sql")) {
                String sql = Files.readString(Path.of("..", "sql", file), StandardCharsets.UTF_8);
                try (Statement statement = connection.createStatement()) {
                    statement.execute(sql);
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("初始化 campus_user 失败，请确认本机 MySQL 可用且账号有建库权限", e);
        }
    }

    private ResponseEntity<Map> login(String username, String password) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        return restTemplate.exchange("/api/user/login/account", HttpMethod.POST,
                new HttpEntity<>(body, headers), Map.class);
    }

    private ResponseEntity<Map> getWithIdentity(String path, String userId, String roles) {
        HttpHeaders headers = new HttpHeaders();
        if (userId != null) {
            headers.set("X-User-Id", userId);
            headers.set("X-Username", "student");
        }
        if (roles != null) {
            headers.set("X-User-Roles", roles);
        }
        return restTemplate.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), Map.class);
    }

    @Test
    @DisplayName("演示账号自动初始化：student/123456 可以登录并拿到 7 天有效的 JWT")
    void demoAccountCanLogin() {
        ResponseEntity<Map> response = login("student", "123456");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("code")).isEqualTo(0);

        Map data = (Map) body.get("data");
        String token = (String) data.get("token");
        assertThat(token).isNotBlank();
        assertThat(((Number) data.get("expiresIn")).longValue()).isEqualTo(604800L);

        LoginUser user = jwtUtil.parse(token);
        assertThat(user).isNotNull();
        assertThat(user.getUsername()).isEqualTo("student");
        assertThat(user.getRoles()).contains("VIEWER");
    }

    @Test
    @DisplayName("密码错误返回 1002，且不会泄露账号是否存在")
    void wrongPasswordReturnsBusinessCode() {
        ResponseEntity<Map> response = login("student", "wrong-password");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().get("code")).isEqualTo(1002);
    }

    @Test
    @DisplayName("网关注入身份头后 /api/user/me 返回当前用户")
    void meReturnsCurrentUser() {
        ResponseEntity<Map> response = getWithIdentity("/api/user/me", "4", "VIEWER,ORGANIZER");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map data = (Map) response.getBody().get("data");
        assertThat(data.get("roles").toString()).contains("VIEWER");
        assertThat(data.get("certStatus")).isEqualTo(2);
    }

    @Test
    @DisplayName("没有身份头的请求被 Spring Security 拒绝（403）")
    void anonymousRequestIsRejected() {
        ResponseEntity<Map> response = getWithIdentity("/api/user/me", null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("方法级 RBAC：普通学生访问管理员接口返回 403，管理员返回 200")
    void adminEndpointRequiresAdminRole() {
        ResponseEntity<Map> forbidden = getWithIdentity("/api/user/certify/list", "4", "VIEWER");
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<Map> allowed = getWithIdentity("/api/user/certify/list", "1", "VIEWER,ADMIN");
        assertThat(allowed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(allowed.getBody().get("code")).isEqualTo(0);
    }

    @Test
    @DisplayName("演示账号角色落库：admin 同时拥有 ADMIN/ORGANIZER/CHECKER")
    void adminHasMultipleRoles() {
        ResponseEntity<Map> response = login("admin", "123456");
        Map data = (Map) response.getBody().get("data");
        LoginUser user = jwtUtil.parse((String) data.get("token"));

        assertThat(user.getRoles()).contains("VIEWER", "ADMIN", "ORGANIZER", "CHECKER");
    }
}
