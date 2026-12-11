package com.campus.ticket.order.db;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 数据库层验收测试：直接执行项目自带的 {@code sql/*.sql}，验证表结构、索引、
 * 字符集，以及「条件更新防超卖 / 唯一索引防重复 / 状态机幂等 / 积分上下限」。
 *
 * <p>默认跳过，使用 {@code mvn test -Dmysql.it=true} 开启。执行会重建
 * {@code campus_*} 四个库，请勿指向有真实数据的实例。</p>
 */
@EnabledIfSystemProperty(named = "mysql.it", matches = "true")
@DisplayName("MySQL 集成：建库脚本与数据约束")
class DatabaseAcceptanceMySqlTest {

    private static final String HOST = System.getProperty("mysql.host", "127.0.0.1");
    private static final String PORT = System.getProperty("mysql.port", "3306");
    private static final String USER = System.getProperty("mysql.user", "root");
    private static final String PASSWORD = System.getProperty("mysql.password", "123456");

    private static final String BASE_URL = "jdbc:mysql://" + HOST + ":" + PORT
            + "/?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
            + "&useSSL=false&allowPublicKeyRetrieval=true&allowMultiQueries=true";

    @BeforeAll
    static void initSchema() throws Exception {
        try (Connection connection = DriverManager.getConnection(BASE_URL, USER, PASSWORD)) {
            for (String file : List.of("00-databases.sql", "01-campus-user.sql", "02-campus-activity.sql",
                    "03-campus-order.sql", "04-campus-credit.sql")) {
                String sql = Files.readString(Path.of("..", "sql", file), StandardCharsets.UTF_8);
                try (Statement statement = connection.createStatement()) {
                    statement.execute(sql);
                }
            }
        }
    }

    private static Connection connect() throws SQLException {
        String url = "jdbc:mysql://" + HOST + ":" + PORT + "/campus_order"
                + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
                + "&useSSL=false&allowPublicKeyRetrieval=true";
        return DriverManager.getConnection(url, USER, PASSWORD);
    }

    private static long queryLong(Connection connection, String sql, Object... args) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static long insertActivity(Connection connection, int capacity, int remaining) throws SQLException {
        LocalDateTime start = LocalDateTime.now().plusDays(1).withNano(0);
        String sql = "INSERT INTO campus_activity.activity(title, start_time, end_time, capacity, remaining, status, is_hot, min_credit) "
                + "VALUES (?, ?, ?, ?, ?, 2, 0, 0)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, "DB 验收活动");
            statement.setObject(2, start);
            statement.setObject(3, start.plusHours(2));
            statement.setInt(4, capacity);
            statement.setInt(5, remaining);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private static long insertOrder(Connection connection, long activityId, long userId, String status)
            throws SQLException {
        String sql = "INSERT INTO enrollment_order(order_no, activity_id, user_id, status, ticket_code, credit_cost, "
                + "activity_title, activity_start_time, activity_end_time) "
                + "VALUES (?, ?, ?, ?, ?, 5, 'DB 验收活动', NOW(), DATE_ADD(NOW(), INTERVAL 2 HOUR))";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, "EO" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
            statement.setLong(2, activityId);
            statement.setLong(3, userId);
            statement.setString(4, status);
            statement.setString(5, "CT" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    @Test
    @DisplayName("SQL 脚本建出 4 个库、8 张业务表、3 张 undo_log")
    void schemaIsComplete() throws SQLException {
        try (Connection connection = DriverManager.getConnection(BASE_URL, USER, PASSWORD)) {
            assertThat(queryLong(connection,
                    "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name LIKE 'campus\\_%'"))
                    .isEqualTo(4);
            assertThat(queryLong(connection,
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='campus_user' "
                            + "AND table_name IN ('sys_user','sys_user_role')")).isEqualTo(2);
            assertThat(queryLong(connection,
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='campus_activity' "
                            + "AND table_name IN ('activity','undo_log')")).isEqualTo(2);
            assertThat(queryLong(connection,
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='campus_order' "
                            + "AND table_name IN ('enrollment_order','undo_log')")).isEqualTo(2);
            assertThat(queryLong(connection,
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='campus_credit' "
                            + "AND table_name IN ('credit_account','credit_log','undo_log')")).isEqualTo(3);
        }
    }

    @Test
    @DisplayName("所有表使用 utf8mb4，支持中文与 emoji 昵称")
    void tablesUseUtf8mb4() throws SQLException {
        try (Connection connection = DriverManager.getConnection(BASE_URL, USER, PASSWORD)) {
            for (String table : List.of("campus_user.sys_user", "campus_activity.activity",
                    "campus_order.enrollment_order", "campus_credit.credit_log")) {
                String[] parts = table.split("\\.");
                String collation = String.valueOf(queryLongAsString(connection,
                        "SELECT table_collation FROM information_schema.tables WHERE table_schema=? AND table_name=?",
                        parts[0], parts[1]));
                assertThat(collation).startsWith("utf8mb4");
            }
        }
    }

    private static Object queryLongAsString(Connection connection, String sql, Object... args) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getObject(1);
            }
        }
    }

    @Test
    @DisplayName("关键唯一索引存在：uk_activity_user / uk_ticket_code / uk_username / ux_undo_log")
    void uniqueIndexesExist() throws SQLException {
        try (Connection connection = DriverManager.getConnection(BASE_URL, USER, PASSWORD)) {
            assertThat(queryLong(connection,
                    "SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics "
                            + "WHERE table_schema='campus_user' AND table_name='sys_user' AND index_name='uk_username'"))
                    .isEqualTo(1);
            assertThat(queryLong(connection,
                    "SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics "
                            + "WHERE table_schema='campus_order' AND table_name='enrollment_order' "
                            + "AND index_name IN ('uk_activity_user','uk_ticket_code')")).isEqualTo(2);
            for (String db : List.of("campus_activity", "campus_order", "campus_credit")) {
                assertThat(queryLong(connection,
                        "SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics "
                                + "WHERE table_schema=? AND table_name='undo_log' AND index_name='ux_undo_log'", db))
                        .as("undo_log 唯一索引：%s", db).isEqualTo(1);
            }
        }
    }

    @Test
    @DisplayName("防超卖：remaining>0 条件更新在只剩 1 个名额时只有一次成功")
    void conditionalUpdatePreventsOversell() throws SQLException {
        try (Connection connection = connect()) {
            long activityId = insertActivity(connection, 2, 1);
            String sql = "UPDATE campus_activity.activity SET remaining = remaining - 1 WHERE id = ? AND remaining > 0";

            assertThat(update(connection, sql, activityId)).isEqualTo(1);
            assertThat(update(connection, sql, activityId)).isZero();
            assertThat(queryLong(connection, "SELECT remaining FROM campus_activity.activity WHERE id = ?", activityId)).isZero();
        }
    }

    @Test
    @DisplayName("名额回补封顶：remaining<capacity 条件更新在满员时不会 +1")
    void restoreIsCappedAtCapacity() throws SQLException {
        try (Connection connection = connect()) {
            long activityId = insertActivity(connection, 10, 10);
            String sql = "UPDATE campus_activity.activity SET remaining = remaining + 1 WHERE id = ? AND remaining < capacity";

            assertThat(update(connection, sql, activityId)).isZero();
            assertThat(queryLong(connection, "SELECT remaining FROM campus_activity.activity WHERE id = ?", activityId))
                    .isEqualTo(10);
        }
    }

    @Test
    @DisplayName("同一用户同一活动只能有一条报名记录（并发重复提交兜底）")
    void duplicateEnrollmentIsRejectedByUniqueKey() throws SQLException {
        try (Connection connection = connect()) {
            long activityId = insertActivity(connection, 10, 9);
            long userId = 90001L;
            insertOrder(connection, activityId, userId, "PENDING_CHECKIN");

            assertThatThrownBy(() -> insertOrder(connection, activityId, userId, "PENDING_CHECKIN"))
                    .isInstanceOf(SQLIntegrityConstraintViolationException.class);
        }
    }

    @Test
    @DisplayName("票码全局唯一，不能被两笔订单复用")
    void ticketCodeIsGloballyUnique() throws SQLException {
        try (Connection connection = connect()) {
            long activityId = insertActivity(connection, 10, 9);
            String ticketCode = "CTUNIQUE12345678";
            insertOrderWithTicket(connection, activityId, 91001L, ticketCode);

            assertThatThrownBy(() -> insertOrderWithTicket(connection, activityId, 91002L, ticketCode))
                    .isInstanceOf(SQLIntegrityConstraintViolationException.class);
        }
    }

    private static void insertOrderWithTicket(Connection connection, long activityId, long userId, String ticketCode)
            throws SQLException {
        String sql = "INSERT INTO enrollment_order(order_no, activity_id, user_id, status, ticket_code, credit_cost) "
                + "VALUES (?, ?, ?, 'PENDING_CHECKIN', ?, 5)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, "EO" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
            statement.setLong(2, activityId);
            statement.setLong(3, userId);
            statement.setString(4, ticketCode);
            statement.executeUpdate();
        }
    }

    @Test
    @DisplayName("状态机幂等：WHERE status='PENDING_CHECKIN' 的核销只有第一次生效")
    void stateTransitionIsIdempotent() throws SQLException {
        try (Connection connection = connect()) {
            long activityId = insertActivity(connection, 10, 9);
            long orderId = insertOrder(connection, activityId, 92001L, "PENDING_CHECKIN");
            String sql = "UPDATE enrollment_order SET status='CHECKED_IN', checked_at=NOW() "
                    + "WHERE id=? AND status='PENDING_CHECKIN' AND deleted=0";

            assertThat(update(connection, sql, orderId)).isEqualTo(1);
            assertThat(update(connection, sql, orderId)).isZero();
        }
    }

    @Test
    @DisplayName("积分下限 0 / 上限 200：爽约扣分与返还都不会越界")
    void creditScoreIsClamped() throws SQLException {
        try (Connection connection = DriverManager.getConnection(
                "jdbc:mysql://" + HOST + ":" + PORT + "/campus_credit"
                        + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
                        + "&useSSL=false&allowPublicKeyRetrieval=true", USER, PASSWORD)) {
            String insert = "INSERT INTO credit_account(user_id, score) VALUES (?, ?)";
            insert(connection, insert, 93001L, 3);
            insert(connection, insert, 93002L, 199);

            update(connection, "UPDATE credit_account SET score = GREATEST(score - 10, 0) WHERE user_id = ?", 93001L);
            update(connection, "UPDATE credit_account SET score = LEAST(score + 5, 200) WHERE user_id = ?", 93002L);

            assertThat(queryLong(connection, "SELECT score FROM credit_account WHERE user_id = ?", 93001L))
                    .isZero();
            assertThat(queryLong(connection, "SELECT score FROM credit_account WHERE user_id = ?", 93002L))
                    .isEqualTo(200);
        }
    }

    private static int update(Connection connection, String sql, Object... args) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement.executeUpdate();
        }
    }

    private static void insert(Connection connection, String sql, Object... args) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            statement.executeUpdate();
        }
    }
}
