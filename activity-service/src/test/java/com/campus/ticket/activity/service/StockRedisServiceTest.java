package com.campus.ticket.activity.service;

import com.campus.ticket.common.constant.RedisKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Redis 名额闸门的降级行为。
 * <p>Redis 是「快速失败」层而不是事实来源：缓存缺失或 Redis 宕机时，
 * 必须放行给数据库条件更新兜底，绝不能把正常报名全部拦截。</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("StockRedisService 名额预扣与降级")
class StockRedisServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;

    private StockRedisService service;

    private final DefaultRedisScript<Long> deductScript =
            new DefaultRedisScript<>("return 1", Long.class);
    private final DefaultRedisScript<Long> restoreScript =
            new DefaultRedisScript<>("return 1", Long.class);

    @BeforeEach
    void setUp() {
        service = new StockRedisService(redisTemplate, deductScript, restoreScript);
    }

    @Test
    @DisplayName("预扣成功返回剩余名额")
    void tryDeductReturnsRemaining() {
        when(redisTemplate.execute(eq(deductScript), anyList(), eq("1"))).thenReturn(3L);

        assertThat(service.tryDeduct(1L, 1)).isEqualTo(3L);
    }

    @Test
    @DisplayName("脚本返回 0 表示名额不足，直接快速失败")
    void tryDeductReturnsZeroWhenSoldOut() {
        when(redisTemplate.execute(eq(deductScript), anyList(), eq("1"))).thenReturn(0L);

        assertThat(service.tryDeduct(1L, 1)).isZero();
    }

    @Test
    @DisplayName("缓存未初始化（脚本返回 null）时返回 -1，由数据库兜底")
    void tryDeductReturnsMissingWhenNoKey() {
        when(redisTemplate.execute(eq(deductScript), anyList(), eq("1"))).thenReturn(null);

        assertThat(service.tryDeduct(1L, 1)).isEqualTo(StockRedisService.STOCK_KEY_MISSING);
    }

    @Test
    @DisplayName("Redis 不可用时降级放行，不阻断报名主链路")
    void tryDeductDegradesWhenRedisDown() {
        when(redisTemplate.execute(eq(deductScript), anyList(), eq("1")))
                .thenThrow(new RedisConnectionFailureException("connection refused"));

        assertThat(service.tryDeduct(1L, 1)).isEqualTo(StockRedisService.STOCK_KEY_MISSING);
    }

    @Test
    @DisplayName("回补异常被吞掉，不影响事务提交（数据库仍是事实来源）")
    void restoreSwallowsRedisError() {
        when(redisTemplate.execute(eq(restoreScript), anyList(), eq("1")))
                .thenThrow(new RedisConnectionFailureException("connection refused"));

        assertThatCode(() -> service.restore(1L, 1)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("同步名额写入 activity:stock:{id}")
    void syncWritesStockKey() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        service.sync(9L, 42);

        verify(valueOps).set(RedisKey.activityStock(9L), "42");
    }

    @Test
    @DisplayName("下架活动删除名额 key")
    void removeDeletesStockKey() {
        service.remove(9L);

        verify(redisTemplate).delete(RedisKey.activityStock(9L));
    }
}
