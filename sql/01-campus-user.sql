-- =============================================================
-- 用户库 campus_user
-- =============================================================
USE campus_user;

DROP TABLE IF EXISTS sys_user_role;
DROP TABLE IF EXISTS sys_user;

CREATE TABLE sys_user
(
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    open_id     VARCHAR(64)              DEFAULT NULL COMMENT '微信 openid',
    username    VARCHAR(64)              DEFAULT NULL COMMENT '账号（演示用）',
    password    VARCHAR(128)             DEFAULT NULL COMMENT 'BCrypt 密码（演示用）',
    nickname    VARCHAR(64)              DEFAULT NULL COMMENT '昵称',
    avatar      VARCHAR(255)             DEFAULT NULL COMMENT '头像',
    real_name   VARCHAR(64)              DEFAULT NULL COMMENT '真实姓名',
    student_no  VARCHAR(32)              DEFAULT NULL COMMENT '学号',
    phone       VARCHAR(20)              DEFAULT NULL COMMENT '手机号',
    cert_status TINYINT         NOT NULL DEFAULT 0 COMMENT '0 未认证 1 待审核 2 已认证 3 已驳回',
    status      TINYINT         NOT NULL DEFAULT 1 COMMENT '1 正常 0 禁用',
    cert_remark VARCHAR(255)             DEFAULT NULL COMMENT '认证驳回原因',
    create_time DATETIME                 DEFAULT NULL,
    update_time DATETIME                 DEFAULT NULL,
    deleted     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_open_id (open_id),
    UNIQUE KEY uk_username (username),
    KEY idx_cert_status (cert_status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT '平台用户';

CREATE TABLE sys_user_role
(
    id        BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id   BIGINT          NOT NULL COMMENT '用户 id',
    role_code VARCHAR(32)     NOT NULL COMMENT 'VIEWER/ORGANIZER/CHECKER/ADMIN',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_role (user_id, role_code)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT '用户角色关联';

-- 演示账号由 user-service 启动时自动创建（BCrypt 加密，密码 123456）
-- admin / organizer / checker / student
