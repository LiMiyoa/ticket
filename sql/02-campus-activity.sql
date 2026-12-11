-- =============================================================
-- 活动库 campus_activity
-- =============================================================
USE campus_activity;

DROP TABLE IF EXISTS activity;
DROP TABLE IF EXISTS undo_log;

CREATE TABLE activity
(
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    title           VARCHAR(128)    NOT NULL COMMENT '活动标题',
    cover_url       VARCHAR(255)             DEFAULT NULL COMMENT '封面图',
    category        VARCHAR(32)              DEFAULT NULL COMMENT '讲座/文艺/体育/志愿/竞赛',
    location        VARCHAR(128)             DEFAULT NULL COMMENT '活动地点',
    start_time      DATETIME        NOT NULL COMMENT '开始时间',
    end_time        DATETIME        NOT NULL COMMENT '结束时间',
    capacity        INT             NOT NULL DEFAULT 0 COMMENT '总名额',
    remaining       INT             NOT NULL DEFAULT 0 COMMENT '剩余名额（数据库最终一致）',
    is_hot          TINYINT         NOT NULL DEFAULT 0 COMMENT '是否热门 1 是',
    min_credit      INT             NOT NULL DEFAULT 0 COMMENT '报名所需最低诚信分',
    description     TEXT                     DEFAULT NULL COMMENT '活动详情',
    organizer_id    BIGINT                   DEFAULT 0 COMMENT '主办方用户 id',
    organizer_name  VARCHAR(64)              DEFAULT NULL COMMENT '主办方名称',
    status          TINYINT         NOT NULL DEFAULT 0 COMMENT '0 草稿 1 待审核 2 已发布 3 已驳回 4 已下架',
    audit_remark    VARCHAR(255)             DEFAULT NULL COMMENT '审核意见',
    create_time     DATETIME                 DEFAULT NULL,
    update_time     DATETIME                 DEFAULT NULL,
    deleted         TINYINT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_status_start (status, start_time),
    KEY idx_organizer (organizer_id),
    KEY idx_category (category)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT '校园活动';

-- Seata AT 模式回滚日志（每个参与全局事务的库都必须有）
CREATE TABLE undo_log
(
    branch_id     BIGINT       NOT NULL COMMENT '分支事务 id',
    xid           VARCHAR(128) NOT NULL COMMENT '全局事务 id',
    context       VARCHAR(128) NOT NULL COMMENT 'undo_log 上下文',
    rollback_info LONGBLOB     NOT NULL COMMENT '回滚信息',
    log_status    INT          NOT NULL COMMENT '0 正常 1 已提交',
    log_created   DATETIME(6)  NOT NULL,
    log_modified  DATETIME(6)  NOT NULL,
    UNIQUE KEY ux_undo_log (xid, branch_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT 'Seata AT 回滚日志';
