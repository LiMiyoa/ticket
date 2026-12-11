-- =============================================================
-- 校园活动预约与电子票核销平台 - 数据库初始化
-- 说明：按微服务拆分数据库，服务之间不跨库访问，Seata 负责跨库一致性
--   campus_user     用户与角色
--   campus_activity 活动与名额
--   campus_order    报名订单（电子票）
--   campus_credit   诚信积分
-- =============================================================

CREATE DATABASE IF NOT EXISTS campus_user
    DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE DATABASE IF NOT EXISTS campus_activity
    DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE DATABASE IF NOT EXISTS campus_order
    DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE DATABASE IF NOT EXISTS campus_credit
    DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
