-- =============================================================
-- 订单库 campus_order
-- =============================================================
USE campus_order;

DROP TABLE IF EXISTS enrollment_order;
DROP TABLE IF EXISTS undo_log;

CREATE TABLE enrollment_order
(
    id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no            VARCHAR(32)     NOT NULL COMMENT '订单号',
    activity_id         BIGINT          NOT NULL COMMENT '活动 id',
    user_id             BIGINT          NOT NULL COMMENT '报名用户 id',
    activity_title      VARCHAR(128)             DEFAULT NULL COMMENT '活动标题快照',
    activity_start_time DATETIME                 DEFAULT NULL COMMENT '开始时间快照',
    activity_end_time   DATETIME                 DEFAULT NULL COMMENT '结束时间快照',
    activity_location   VARCHAR(128)             DEFAULT NULL COMMENT '地点快照',
    status              VARCHAR(20)     NOT NULL DEFAULT 'PENDING_CHECKIN'
        COMMENT 'PENDING_CHECKIN 待核销 / CHECKED_IN 已核销 / CANCELLED 已取消 / NO_SHOW 已爽约',
    ticket_code         VARCHAR(32)     NOT NULL COMMENT '电子票码',
    credit_cost         INT             NOT NULL DEFAULT 5 COMMENT '扣除的诚信保证金',
    checked_at          DATETIME                 DEFAULT NULL COMMENT '核销时间',
    checkin_by          BIGINT                   DEFAULT NULL COMMENT '核销员 id',
    cancel_time         DATETIME                 DEFAULT NULL COMMENT '取消时间',
    remark              VARCHAR(255)             DEFAULT NULL,
    create_time         DATETIME                 DEFAULT NULL,
    update_time         DATETIME                 DEFAULT NULL,
    deleted             TINYINT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    -- 同一用户同一活动只能有一条报名记录（取消后可复用该行重新报名）
    UNIQUE KEY uk_activity_user (activity_id, user_id),
    UNIQUE KEY uk_ticket_code (ticket_code),
    KEY idx_user_status (user_id, status),
    KEY idx_activity (activity_id),
    KEY idx_status_end (status, activity_end_time)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT '报名订单（电子票）';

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
