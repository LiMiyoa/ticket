package com.campus.ticket.credit;

import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.exception.BizException;
import com.campus.ticket.credit.dto.CreditAccountVO;
import com.campus.ticket.credit.dto.CreditChangeRequest;
import com.campus.ticket.credit.entity.CreditLog;
import com.campus.ticket.credit.service.CreditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 积分服务真实 MySQL 集成测试：验证 Mapper 条件更新（余额不足/封顶/下限）与流水记账的一致性。
 * <p>默认跳过，使用 {@code -Dmysql.it=true} 执行；会重建 campus_credit 库。</p>
 */
@EnabledIfSystemProperty(named = "mysql.it", matches = "true")
@SpringBootTest(
        classes = CreditApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "spring.cloud.nacos.discovery.enabled=false",
                "spring.cloud.service-registry.auto-registration.enabled=false",
                "spring.boot.admin.client.enabled=false",
                "seata.enabled=false",
                "seata.enable-auto-data-source-proxy=false",
                "ticket.jwt.secret=campus-ticket-platform-jwt-secret-key-for-integration-test-2025",
                "logging.level.com.campus.ticket=warn",
                "logging.level.org.springframework=warn"
        })
@DisplayName("MySQL 集成：积分服务")
class CreditServiceMySqlTest {

    private static final String HOST = System.getProperty("mysql.host", "127.0.0.1");
    private static final String PORT = System.getProperty("mysql.port", "3306");
    private static final String USER = System.getProperty("mysql.user", "root");
    private static final String PASSWORD = System.getProperty("mysql.password", "123456");

    static {
        if (Boolean.getBoolean("mysql.it")) {
            initSchema();
        }
    }

    @Autowired
    private CreditService creditService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static void initSchema() {
        String url = "jdbc:mysql://" + HOST + ":" + PORT
                + "/?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
                + "&useSSL=false&allowPublicKeyRetrieval=true&allowMultiQueries=true";
        try (Connection connection = DriverManager.getConnection(url, USER, PASSWORD)) {
            for (String file : List.of("00-databases.sql", "04-campus-credit.sql")) {
                String sql = Files.readString(Path.of("..", "sql", file), StandardCharsets.UTF_8);
                try (Statement statement = connection.createStatement()) {
                    statement.execute(sql);
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("初始化 campus_credit 失败，请确认本机 MySQL 可用", e);
        }
    }

    @BeforeEach
    void clean() {
        jdbcTemplate.update("DELETE FROM credit_log");
        jdbcTemplate.update("DELETE FROM credit_account");
    }

    private static CreditChangeRequest request(long userId, int amount, String bizType) {
        CreditChangeRequest request = new CreditChangeRequest();
        request.setUserId(userId);
        request.setAmount(amount);
        request.setBizType(bizType);
        request.setRefOrderId(88L);
        request.setRemark("集成测试");
        return request;
    }

    @Test
    @DisplayName("首次扣分自动开户：100 → 95，INIT 与 ENROLL 两条流水，余额与流水一致")
    void firstDeductCreatesAccountAndLogs() {
        Integer score = creditService.deduct(request(1001L, 5, CreditLog.BIZ_ENROLL));

        assertThat(score).isEqualTo(95);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT score FROM credit_account WHERE user_id = 1001", Integer.class)).isEqualTo(95);
        List<Map<String, Object>> logs = jdbcTemplate.queryForList(
                "SELECT change_amount, balance, biz_type FROM credit_log WHERE user_id = 1001 ORDER BY id");
        assertThat(logs).hasSize(2);
        assertThat(logs.get(0).get("biz_type")).isEqualTo(CreditLog.BIZ_INIT);
        assertThat(((Number) logs.get(0).get("change_amount")).intValue()).isEqualTo(100);
        assertThat(logs.get(1).get("biz_type")).isEqualTo(CreditLog.BIZ_ENROLL);
        assertThat(((Number) logs.get(1).get("change_amount")).intValue()).isEqualTo(-5);
        assertThat(((Number) logs.get(1).get("balance")).intValue()).isEqualTo(95);
    }

    @Test
    @DisplayName("余额不足时 SQL 条件更新影响 0 行，抛 3001 且不产生扣分流水")
    void insufficientScoreThrowsAndRollsBack() {
        jdbcTemplate.update("INSERT INTO credit_account(user_id, score) VALUES (1002, 4)");

        assertThatThrownBy(() -> creditService.deduct(request(1002L, 5, CreditLog.BIZ_ENROLL)))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.CREDIT_NOT_ENOUGH.getCode());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT score FROM credit_account WHERE user_id = 1002", Integer.class)).isEqualTo(4);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM credit_log WHERE user_id = 1002", Integer.class)).isZero();
    }

    @Test
    @DisplayName("返还封顶 200：199 + 5 只入账 1，流水记录实际值")
    void refundIsCappedAndLogsActualDelta() {
        jdbcTemplate.update("INSERT INTO credit_account(user_id, score) VALUES (1003, 199)");

        Integer score = creditService.refund(request(1003L, 5, CreditLog.BIZ_CANCEL_REFUND));

        assertThat(score).isEqualTo(200);
        Map<String, Object> log = jdbcTemplate.queryForMap(
                "SELECT change_amount, balance FROM credit_log WHERE user_id = 1003");
        assertThat(((Number) log.get("change_amount")).intValue()).isEqualTo(1);
        assertThat(((Number) log.get("balance")).intValue()).isEqualTo(200);
    }

    @Test
    @DisplayName("爽约扣分最低到 0：3 - 10 实际只扣 3，流水为 -3")
    void penaltyStopsAtZero() {
        jdbcTemplate.update("INSERT INTO credit_account(user_id, score) VALUES (1004, 3)");

        Integer score = creditService.penalty(request(1004L, 10, CreditLog.BIZ_NO_SHOW_PENALTY));

        assertThat(score).isZero();
        Map<String, Object> log = jdbcTemplate.queryForMap(
                "SELECT change_amount, biz_type FROM credit_log WHERE user_id = 1004");
        assertThat(((Number) log.get("change_amount")).intValue()).isEqualTo(-3);
        assertThat(log.get("biz_type")).isEqualTo(CreditLog.BIZ_NO_SHOW_PENALTY);
    }

    @Test
    @DisplayName("账户等级由数据库余额实时计算")
    void levelComesFromRealScore() {
        jdbcTemplate.update("INSERT INTO credit_account(user_id, score) VALUES (1005, 59)");
        CreditAccountVO limited = creditService.account(1005L);
        assertThat(limited.getScore()).isEqualTo(59);
        assertThat(limited.getLevel()).isEqualTo("LIMITED");

        jdbcTemplate.update("UPDATE credit_account SET score = 100 WHERE user_id = 1005");
        assertThat(creditService.account(1005L).getLevel()).isEqualTo("EXCELLENT");
    }
}
