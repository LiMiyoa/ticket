package com.campus.ticket.activity.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.ticket.activity.dto.ActivityCreateRequest;
import com.campus.ticket.activity.dto.ActivityQuery;
import com.campus.ticket.activity.dto.ActivityVO;
import com.campus.ticket.activity.entity.Activity;
import com.campus.ticket.activity.mapper.ActivityMapper;
import com.campus.ticket.common.api.PageResult;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.constant.RedisKey;
import com.campus.ticket.common.exception.BizException;
import com.campus.ticket.common.security.LoginUser;
import com.campus.ticket.common.security.UserContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ActivityService 活动生命周期")
class ActivityServiceTest {

    @Mock
    private ActivityMapper activityMapper;
    @Mock
    private StockRedisService stockRedisService;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;

    private ActivityService activityService;

    @BeforeEach
    void setUp() {
        activityService = new ActivityService(activityMapper, stockRedisService, redisTemplate, new ObjectMapper());
        UserContext.set(new LoginUser(100L, "organizer", "校学生会", List.of("VIEWER", "ORGANIZER")));
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    private static ActivityCreateRequest request(LocalDateTime start, LocalDateTime end) {
        ActivityCreateRequest request = new ActivityCreateRequest();
        request.setTitle("测试活动");
        request.setCategory("讲座");
        request.setLocation("报告厅");
        request.setStartTime(start);
        request.setEndTime(end);
        request.setCapacity(50);
        request.setHot(true);
        request.setMinCredit(60);
        request.setDescription("描述");
        return request;
    }

    private static Activity activity(long id, int status, int remaining) {
        Activity activity = new Activity();
        activity.setId(id);
        activity.setTitle("活动" + id);
        activity.setCapacity(100);
        activity.setRemaining(remaining);
        activity.setStatus(status);
        activity.setOrganizerId(100L);
        activity.setStartTime(LocalDateTime.now().plusDays(1));
        activity.setEndTime(LocalDateTime.now().plusDays(1).plusHours(2));
        return activity;
    }

    @Test
    @DisplayName("发布活动：默认生成草稿，剩余名额等于总名额，主办方取当前登录人")
    void createBuildsDraft() {
        LocalDateTime start = LocalDateTime.now().plusDays(2);
        doAnswer(invocation -> {
            Activity saved = invocation.getArgument(0);
            saved.setId(10L);
            return 1;
        }).when(activityMapper).insert(any(Activity.class));

        Long id = activityService.create(request(start, start.plusHours(2)));

        ArgumentCaptor<Activity> captor = ArgumentCaptor.forClass(Activity.class);
        verify(activityMapper).insert(captor.capture());
        Activity saved = captor.getValue();
        assertThat(id).isEqualTo(10L);
        assertThat(saved.getStatus()).isEqualTo(Activity.STATUS_DRAFT);
        assertThat(saved.getRemaining()).isEqualTo(50);
        assertThat(saved.getOrganizerId()).isEqualTo(100L);
        assertThat(saved.getIsHot()).isEqualTo(1);
        assertThat(saved.getMinCredit()).isEqualTo(60);
    }

    @Test
    @DisplayName("结束时间早于开始时间被拒绝（2004 参数错误）")
    void createRejectsInvalidTimeRange() {
        LocalDateTime start = LocalDateTime.now().plusDays(2);

        assertThatThrownBy(() -> activityService.create(request(start, start.minusHours(1))))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.PARAM_ERROR.getCode());
    }

    @Test
    @DisplayName("开始时间早于当前时间被拒绝，避免发布过期活动")
    void createRejectsPastStartTime() {
        LocalDateTime start = LocalDateTime.now().minusHours(1);

        assertThatThrownBy(() -> activityService.create(request(start, start.plusHours(1))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("开始时间");
    }

    @Test
    @DisplayName("只有草稿/驳回状态可以提交审核")
    void submitOnlyFromDraftOrRejected() {
        when(activityMapper.selectById(1L)).thenReturn(activity(1L, Activity.STATUS_PUBLISHED, 10));

        assertThatThrownBy(() -> activityService.submit(1L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ACTIVITY_STATE_ERROR.getCode());
    }

    @Test
    @DisplayName("审核通过：状态置为已发布，并把剩余名额同步到 Redis")
    void auditPassPublishesAndSyncsStock() {
        when(activityMapper.selectById(1L)).thenReturn(activity(1L, Activity.STATUS_PENDING, 37));

        activityService.audit(1L, true, null);

        ArgumentCaptor<Activity> captor = ArgumentCaptor.forClass(Activity.class);
        verify(activityMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(Activity.STATUS_PUBLISHED);
        verify(stockRedisService).sync(1L, 37);
    }

    @Test
    @DisplayName("审核驳回：状态置为已驳回并保留审核意见")
    void auditRejectKeepsRemark() {
        when(activityMapper.selectById(2L)).thenReturn(activity(2L, Activity.STATUS_PENDING, 10));

        activityService.audit(2L, false, "封面不合规");

        ArgumentCaptor<Activity> captor = ArgumentCaptor.forClass(Activity.class);
        verify(activityMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(Activity.STATUS_REJECTED);
        assertThat(captor.getValue().getAuditRemark()).isEqualTo("封面不合规");
    }

    @Test
    @DisplayName("已有报名时再次扣名额失败，抛名额已满，Seata 分支回滚")
    void deductStockFailsWhenNoRemaining() {
        when(activityMapper.selectById(3L)).thenReturn(activity(3L, Activity.STATUS_PUBLISHED, 0));
        when(activityMapper.deductStock(3L)).thenReturn(0);

        assertThatThrownBy(() -> activityService.deductStock(3L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.STOCK_EMPTY.getCode());
    }

    @Test
    @DisplayName("扣名额成功后立即失效详情缓存，详情页不会继续显示旧名额")
    void deductStockEvictsDetailCache() {
        when(activityMapper.selectById(4L)).thenReturn(activity(4L, Activity.STATUS_PUBLISHED, 5));
        when(activityMapper.deductStock(4L)).thenReturn(1);

        activityService.deductStock(4L);

        verify(redisTemplate).delete(RedisKey.activityDetail(4L));
    }

    @Test
    @DisplayName("回补名额达到上限时抛数据不一致，避免 remaining 超过 capacity")
    void restoreStockRejectsOverflow() {
        when(activityMapper.restoreStock(5L)).thenReturn(0);

        assertThatThrownBy(() -> activityService.restoreStock(5L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.STOCK_INCONSISTENT.getCode());
    }

    @Test
    @DisplayName("详情缓存命中时直接返回，不回查数据库")
    void detailUsesCache() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(RedisKey.activityDetail(6L)))
                .thenReturn("{\"id\":6,\"title\":\"缓存里的活动\",\"remaining\":9}");

        ActivityVO vo = activityService.detail(6L);

        assertThat(vo.getTitle()).isEqualTo("缓存里的活动");
        assertThat(vo.getRemaining()).isEqualTo(9);
        verify(activityMapper, never()).selectById(anyLong());
    }

    @Test
    @DisplayName("未发布活动对普通用户不可见（管理员/主办方可见）")
    void detailHidesUnpublishedActivity() {
        UserContext.clear();
        when(activityMapper.selectById(7L)).thenReturn(activity(7L, Activity.STATUS_DRAFT, 10));

        assertThatThrownBy(() -> activityService.detail(7L))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ResultCode.ACTIVITY_NOT_PUBLISHED.getCode());
    }

    @Test
    @DisplayName("分页参数归一化：页码至少 1，size 上限 50")
    void pageNormalizesQuery() {
        ActivityQuery query = new ActivityQuery();
        query.setPage(0);
        query.setSize(500);
        when(activityMapper.selectPage(any(Page.class), any())).thenReturn(new Page<>(1, 50));

        PageResult<ActivityVO> result = activityService.page(query);

        ArgumentCaptor<Page<Activity>> captor = ArgumentCaptor.forClass(Page.class);
        verify(activityMapper).selectPage(captor.capture(), any());
        assertThat(captor.getValue().getCurrent()).isEqualTo(1);
        assertThat(captor.getValue().getSize()).isEqualTo(50);
        assertThat(result.getPage()).isEqualTo(1);
        assertThat(result.getSize()).isEqualTo(50);
    }

    @Test
    @DisplayName("下架活动同时清理 Redis 名额缓存与详情缓存")
    void offlineClearsCaches() {
        when(activityMapper.selectById(8L)).thenReturn(activity(8L, Activity.STATUS_PUBLISHED, 10));
        when(activityMapper.updateById(any(Activity.class))).thenReturn(1);

        activityService.offline(8L);

        verify(stockRedisService).remove(8L);
        verify(redisTemplate).delete(RedisKey.activityDetail(8L));
    }
}
