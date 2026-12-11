-- =============================================================
-- 积分库 campus_credit
-- =============================================================
USE campus_credit;

DROP TABLE IF EXISTS credit_account;
DROP TABLE IF EXISTS credit_log;
DROP TABLE IF EXISTS undo_log;

CREATE TABLE credit_account
(
    user_id     BIGINT  NOT NULL COMMENT '用户 id（主键）',
    score       INT     NOT NULL DEFAULT 100 COMMENT '当前诚信分',
    create_time DATETIME         DEFAULT NULL,
    update_time DATETIME         DEFAULT NULL,
    PRIMARY KEY (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT '诚信积分账户';

CREATE TABLE credit_log
(
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id       BIGINT          NOT NULL COMMENT '用户 id',
    change_amount INT             NOT NULL COMMENT '变动值：负扣正返',
    balance       INT             NOT NULL COMMENT '变动后余额',
    biz_type      VARCHAR(32)              DEFAULT NULL
        COMMENT 'INIT/ENROLL/CANCEL_REFUND/CHECKIN_REFUND/NO_SHOW_PENALTY',
    ref_order_id  BIGINT                   DEFAULT NULL COMMENT '关联报名订单',
    remark        VARCHAR(255)             DEFAULT NULL,
    create_time   DATETIME                 DEFAULT NULL,
    update_time   DATETIME                 DEFAULT NULL,
    deleted       TINYINT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_user (user_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT '诚信积分流水';

CREATE TABLE undo_log
(
    branch_id     BIGINT       NOT NULL,
    xid           VARCHAR(128) NOT NULL,
    context       VARCHAR(128) NOT NULL,
    rollback_info LONGBLOB     NOT NULL,
    log_status    INT          NOT NULL,
    log_created   DATETIME(6)  NOT NULL,
    log_modified  DATETIME(6)  NOT NULL,
    UNIQUE KEY ux_undo_log (xid, branch_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT 'Seata AT 回滚日志';
