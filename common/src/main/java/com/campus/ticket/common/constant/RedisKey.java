package com.campus.ticket.common.constant;

/**
 * Redis Key 统一收口，避免各服务拼错。
 */
public final class RedisKey {

    /** 活动名额（Redis 预扣）：activity:stock:{activityId}，value 为剩余名额字符串。 */
    public static final String ACTIVITY_STOCK = "activity:stock:%s";

    /** 活动详情缓存。 */
    public static final String ACTIVITY_DETAIL = "activity:detail:%s";

    /** 报名分布式锁。 */
    public static final String ENROLL_LOCK = "lock:enroll:%s:%s";

    /** 用户角色缓存（user-service）。 */
    public static final String USER_ROLES = "user:roles:%s";

    private RedisKey() {
    }

    public static String activityStock(Long activityId) {
        return String.format(ACTIVITY_STOCK, activityId);
    }

    public static String activityDetail(Long activityId) {
        return String.format(ACTIVITY_DETAIL, activityId);
    }

    public static String enrollLock(Long activityId, Long userId) {
        return String.format(ENROLL_LOCK, activityId, userId);
    }

    public static String userRoles(Long userId) {
        return String.format(USER_ROLES, userId);
    }
}
