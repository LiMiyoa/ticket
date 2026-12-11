package com.campus.ticket.activity.service;

import com.campus.ticket.common.constant.RedisKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;

/**
 * 活动名额的 Redis 层：Lua 脚本原子预扣 / 回补，作为数据库条件更新之前的“快速失败”闸门。
 */
@Slf4j
@Service
public class StockRedisService {

    /** 脚本返回 -1 表示缓存未初始化（放行，由数据库兜底）。 */
    public static final long STOCK_KEY_MISSING = -1L;
    /** 脚本返回 0 表示名额不足。 */
    public static final long STOCK_NOT_ENOUGH = 0L;

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> stockDeductScript;
    private final DefaultRedisScript<Long> stockRestoreScript;

    public StockRedisService(StringRedisTemplate redisTemplate,
                             DefaultRedisScript<Long> stockDeductScript,
                             DefaultRedisScript<Long> stockRestoreScript) {
        this.redisTemplate = redisTemplate;
        this.stockDeductScript = stockDeductScript;
        this.stockRestoreScript = stockRestoreScript;
    }

    /** 同步数据库剩余名额到 Redis。 */
    public void sync(Long activityId, Integer remaining) {
        try {
            redisTemplate.opsForValue().set(RedisKey.activityStock(activityId), String.valueOf(remaining));
        } catch (Exception e) {
            log.warn("同步活动名额到 Redis 失败, activityId={}, err={}", activityId, e.getMessage());
        }
    }

    public void remove(Long activityId) {
        try {
            redisTemplate.delete(RedisKey.activityStock(activityId));
        } catch (Exception e) {
            log.warn("删除活动名额缓存失败, activityId={}, err={}", activityId, e.getMessage());
        }
    }

    /**
     * 预扣名额。
     *
     * @return 剩余名额；-1 表示缓存不存在（放行）；0 表示已无名额
     */
    public long tryDeduct(Long activityId, int quantity) {
        try {
            Long result = redisTemplate.execute(stockDeductScript,
                    Collections.singletonList(RedisKey.activityStock(activityId)),
                    String.valueOf(quantity));
            return result == null ? STOCK_KEY_MISSING : result;
        } catch (Exception e) {
            log.warn("Redis 预扣名额异常，降级由数据库兜底, activityId={}, err={}", activityId, e.getMessage());
            return STOCK_KEY_MISSING;
        }
    }

    /** 事务失败时的名额回补。 */
    public void restore(Long activityId, int quantity) {
        try {
            redisTemplate.execute(stockRestoreScript,
                    Collections.singletonList(RedisKey.activityStock(activityId)),
                    String.valueOf(quantity));
        } catch (Exception e) {
            log.warn("Redis 回补名额异常, activityId={}, err={}", activityId, e.getMessage());
        }
    }
}
