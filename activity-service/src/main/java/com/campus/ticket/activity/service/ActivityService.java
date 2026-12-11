package com.campus.ticket.activity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.ticket.activity.dto.ActivityCreateRequest;
import com.campus.ticket.activity.dto.ActivityInnerVO;
import com.campus.ticket.activity.dto.ActivityQuery;
import com.campus.ticket.activity.dto.ActivityVO;
import com.campus.ticket.activity.entity.Activity;
import com.campus.ticket.activity.mapper.ActivityMapper;
import com.campus.ticket.common.api.PageResult;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.constant.RedisKey;
import com.campus.ticket.common.exception.BizException;
import com.campus.ticket.common.security.LoginUser;
import com.campus.ticket.common.security.RoleEnum;
import com.campus.ticket.common.security.UserContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityService {

    private static final Duration DETAIL_CACHE_TTL = Duration.ofSeconds(60);

    private final ActivityMapper activityMapper;
    private final StockRedisService stockRedisService;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    /* ==================== 主办方 ==================== */

    @Transactional(rollbackFor = Exception.class)
    public Long create(ActivityCreateRequest request) {
        LoginUser user = UserContext.getRequired();
        validateTime(request);
        Activity activity = new Activity();
        activity.setTitle(request.getTitle());
        activity.setCoverUrl(request.getCoverUrl());
        activity.setCategory(request.getCategory());
        activity.setLocation(request.getLocation());
        activity.setStartTime(request.getStartTime());
        activity.setEndTime(request.getEndTime());
        activity.setCapacity(request.getCapacity());
        activity.setRemaining(request.getCapacity());
        activity.setIsHot(Boolean.TRUE.equals(request.getHot()) ? 1 : 0);
        activity.setMinCredit(request.getMinCredit() == null ? 0 : request.getMinCredit());
        activity.setDescription(request.getDescription());
        activity.setOrganizerId(user.getUserId());
        activity.setOrganizerName(user.getUsername());
        activity.setStatus(Activity.STATUS_DRAFT);
        activityMapper.insert(activity);
        log.info("主办方 {} 创建活动 {}（草稿）", user.getUserId(), activity.getId());
        return activity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, ActivityCreateRequest request) {
        Activity activity = getOwnedActivity(id);
        if (activity.getStatus() != Activity.STATUS_DRAFT && activity.getStatus() != Activity.STATUS_REJECTED) {
            throw new BizException(ResultCode.ACTIVITY_STATE_ERROR, "只有草稿或已驳回的活动可以编辑");
        }
        validateTime(request);
        activity.setTitle(request.getTitle());
        activity.setCoverUrl(request.getCoverUrl());
        activity.setCategory(request.getCategory());
        activity.setLocation(request.getLocation());
        activity.setStartTime(request.getStartTime());
        activity.setEndTime(request.getEndTime());
        activity.setCapacity(request.getCapacity());
        activity.setRemaining(request.getCapacity());
        activity.setIsHot(Boolean.TRUE.equals(request.getHot()) ? 1 : 0);
        activity.setMinCredit(request.getMinCredit() == null ? 0 : request.getMinCredit());
        activity.setDescription(request.getDescription());
        activityMapper.updateById(activity);
        evictDetailCache(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void submit(Long id) {
        Activity activity = getOwnedActivity(id);
        if (activity.getStatus() != Activity.STATUS_DRAFT && activity.getStatus() != Activity.STATUS_REJECTED) {
            throw new BizException(ResultCode.ACTIVITY_STATE_ERROR, "只有草稿或已驳回的活动可以提交审核");
        }
        activity.setStatus(Activity.STATUS_PENDING);
        activity.setAuditRemark(null);
        activityMapper.updateById(activity);
        evictDetailCache(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void offline(Long id) {
        Activity activity = activityMapper.selectById(id);
        if (activity == null) {
            throw new BizException(ResultCode.ACTIVITY_NOT_FOUND);
        }
        LoginUser user = UserContext.getRequired();
        boolean admin = user.hasRole(RoleEnum.ADMIN.getCode());
        if (!admin && !user.getUserId().equals(activity.getOrganizerId())) {
            throw new BizException(ResultCode.ACTIVITY_NOT_OWNER);
        }
        activity.setStatus(Activity.STATUS_OFFLINE);
        activityMapper.updateById(activity);
        stockRedisService.remove(id);
        evictDetailCache(id);
    }

    /* ==================== 管理员审核 ==================== */

    @Transactional(rollbackFor = Exception.class)
    public void audit(Long id, boolean pass, String remark) {
        Activity activity = activityMapper.selectById(id);
        if (activity == null) {
            throw new BizException(ResultCode.ACTIVITY_NOT_FOUND);
        }
        if (activity.getStatus() != Activity.STATUS_PENDING) {
            throw new BizException(ResultCode.ACTIVITY_STATE_ERROR, "只有待审核的活动可以审核");
        }
        if (pass) {
            activity.setStatus(Activity.STATUS_PUBLISHED);
            activity.setAuditRemark(null);
            // 发布后把剩余名额刷到 Redis，供下单前快速预扣
            stockRedisService.sync(activity.getId(), activity.getRemaining());
        } else {
            activity.setStatus(Activity.STATUS_REJECTED);
            activity.setAuditRemark(StringUtils.hasText(remark) ? remark : "内容不符合发布规范");
        }
        activityMapper.updateById(activity);
        evictDetailCache(id);
        log.info("活动 {} 审核结果：{}", id, pass ? "通过" : "驳回");
    }

    public PageResult<ActivityVO> pagePending(long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = normalizeSize(size);
        Page<Activity> result = activityMapper.selectPage(new Page<>(current, pageSize),
                Wrappers.<Activity>lambdaQuery()
                        .eq(Activity::getStatus, Activity.STATUS_PENDING)
                        .orderByAsc(Activity::getUpdateTime));
        return toPage(result, current, pageSize);
    }

    /* ==================== 查询 ==================== */

    public PageResult<ActivityVO> page(ActivityQuery query) {
        long current = Math.max(query.getPage(), 1);
        long pageSize = normalizeSize(query.getSize());
        Page<Activity> result = activityMapper.selectPage(
                new Page<>(current, pageSize),
                Wrappers.<Activity>lambdaQuery()
                        .eq(Activity::getStatus, Activity.STATUS_PUBLISHED)
                        .eq(StringUtils.hasText(query.getCategory()), Activity::getCategory, query.getCategory())
                        .eq(query.getHot() != null, Activity::getIsHot, Boolean.TRUE.equals(query.getHot()) ? 1 : 0)
                        .and(StringUtils.hasText(query.getKeyword()),
                                w -> w.like(Activity::getTitle, query.getKeyword())
                                        .or().like(Activity::getLocation, query.getKeyword()))
                        .orderByAsc(Activity::getStartTime));
        return toPage(result, current, pageSize);
    }

    public PageResult<ActivityVO> pageMine(long page, long size) {
        LoginUser user = UserContext.getRequired();
        long current = Math.max(page, 1);
        long pageSize = normalizeSize(size);
        Page<Activity> result = activityMapper.selectPage(new Page<>(current, pageSize),
                Wrappers.<Activity>lambdaQuery()
                        .eq(Activity::getOrganizerId, user.getUserId())
                        .orderByDesc(Activity::getCreateTime));
        return toPage(result, current, pageSize);
    }

    /**
     * 活动详情：Cache-Aside + Sentinel 热点参数限流（见 Controller）。
     */
    public ActivityVO detail(Long id) {
        String cacheKey = RedisKey.activityDetail(id);
        String cached = readCache(cacheKey);
        if (StringUtils.hasText(cached)) {
            try {
                return objectMapper.readValue(cached, ActivityVO.class);
            } catch (Exception e) {
                log.warn("活动详情缓存反序列化失败, id={}", id);
            }
        }
        Activity activity = activityMapper.selectById(id);
        if (activity == null) {
            throw new BizException(ResultCode.ACTIVITY_NOT_FOUND);
        }
        if (activity.getStatus() != Activity.STATUS_PUBLISHED) {
            LoginUser user = UserContext.get();
            boolean privileged = user != null
                    && (user.hasRole(RoleEnum.ADMIN.getCode())
                    || (activity.getOrganizerId() != null && activity.getOrganizerId().equals(user.getUserId())));
            if (!privileged) {
                throw new BizException(ResultCode.ACTIVITY_NOT_PUBLISHED);
            }
        }
        ActivityVO vo = toVO(activity);
        if (activity.getStatus() == Activity.STATUS_PUBLISHED) {
            writeCache(cacheKey, vo);
        }
        return vo;
    }

    public ActivityInnerVO innerGet(Long id) {
        Activity activity = activityMapper.selectById(id);
        if (activity == null) {
            throw new BizException(ResultCode.ACTIVITY_NOT_FOUND);
        }
        ActivityInnerVO vo = new ActivityInnerVO();
        vo.setId(activity.getId());
        vo.setTitle(activity.getTitle());
        vo.setLocation(activity.getLocation());
        vo.setStartTime(activity.getStartTime());
        vo.setEndTime(activity.getEndTime());
        vo.setCapacity(activity.getCapacity());
        vo.setRemaining(activity.getRemaining());
        vo.setIsHot(activity.getIsHot());
        vo.setMinCredit(activity.getMinCredit());
        vo.setStatus(activity.getStatus());
        vo.setOrganizerId(activity.getOrganizerId());
        return vo;
    }

    /**
     * 扣减名额（被 order-service 在 Seata 全局事务中调用）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deductStock(Long id) {
        Activity activity = activityMapper.selectById(id);
        if (activity == null) {
            throw new BizException(ResultCode.ACTIVITY_NOT_FOUND);
        }
        if (activity.getStatus() != Activity.STATUS_PUBLISHED) {
            throw new BizException(ResultCode.ACTIVITY_NOT_PUBLISHED);
        }
        int updated = activityMapper.deductStock(id);
        if (updated == 0) {
            throw new BizException(ResultCode.STOCK_EMPTY);
        }
        // 剩余名额已变化，详情缓存必须失效，避免详情页在 TTL 内一直显示旧名额
        evictDetailCache(id);
    }

    /**
     * 回补名额（取消报名 / 事务回滚补偿）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void restoreStock(Long id) {
        int updated = activityMapper.restoreStock(id);
        if (updated == 0) {
            throw new BizException(ResultCode.STOCK_INCONSISTENT, "名额回补失败，可能已达上限");
        }
        evictDetailCache(id);
    }

    /* ==================== 内部方法 ==================== */

    private Activity getOwnedActivity(Long id) {
        Activity activity = activityMapper.selectById(id);
        if (activity == null) {
            throw new BizException(ResultCode.ACTIVITY_NOT_FOUND);
        }
        LoginUser user = UserContext.getRequired();
        if (!user.hasRole(RoleEnum.ADMIN.getCode()) && !user.getUserId().equals(activity.getOrganizerId())) {
            throw new BizException(ResultCode.ACTIVITY_NOT_OWNER);
        }
        return activity;
    }

    private void validateTime(ActivityCreateRequest request) {
        if (request.getStartTime() == null || request.getEndTime() == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "活动时间不能为空");
        }
        if (request.getEndTime().isBefore(request.getStartTime())) {
            throw new BizException(ResultCode.PARAM_ERROR, "结束时间必须晚于开始时间");
        }
        if (request.getStartTime().isBefore(LocalDateTime.now())) {
            throw new BizException(ResultCode.PARAM_ERROR, "开始时间不能早于当前时间");
        }
    }

    private long normalizeSize(long size) {
        if (size <= 0) {
            return 10;
        }
        return Math.min(size, 50);
    }

    private PageResult<ActivityVO> toPage(Page<Activity> result, long page, long size) {
        List<ActivityVO> records = result.getRecords().stream().map(this::toVO).collect(Collectors.toList());
        return PageResult.of(result.getTotal(), page, size, records);
    }

    public ActivityVO toVO(Activity activity) {
        ActivityVO vo = new ActivityVO();
        vo.setId(activity.getId());
        vo.setTitle(activity.getTitle());
        vo.setCoverUrl(activity.getCoverUrl());
        vo.setCategory(activity.getCategory());
        vo.setLocation(activity.getLocation());
        vo.setStartTime(activity.getStartTime());
        vo.setEndTime(activity.getEndTime());
        vo.setCapacity(activity.getCapacity());
        vo.setRemaining(activity.getRemaining());
        vo.setIsHot(activity.getIsHot());
        vo.setMinCredit(activity.getMinCredit());
        vo.setDescription(activity.getDescription());
        vo.setOrganizerId(activity.getOrganizerId());
        vo.setOrganizerName(activity.getOrganizerName());
        vo.setStatus(activity.getStatus());
        vo.setAuditRemark(activity.getAuditRemark());
        vo.setStatusText(statusText(activity.getStatus()));
        return vo;
    }

    private String statusText(Integer status) {
        if (status == null) {
            return "未知";
        }
        switch (status) {
            case Activity.STATUS_DRAFT:
                return "草稿";
            case Activity.STATUS_PENDING:
                return "待审核";
            case Activity.STATUS_PUBLISHED:
                return "已发布";
            case Activity.STATUS_REJECTED:
                return "已驳回";
            case Activity.STATUS_OFFLINE:
                return "已下架";
            default:
                return "未知";
        }
    }

    private String readCache(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("读取活动缓存失败: {}", e.getMessage());
            return null;
        }
    }

    private void writeCache(String key, ActivityVO vo) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(vo), DETAIL_CACHE_TTL);
        } catch (Exception e) {
            log.warn("写入活动缓存失败: {}", e.getMessage());
        }
    }

    private void evictDetailCache(Long id) {
        try {
            redisTemplate.delete(RedisKey.activityDetail(id));
        } catch (Exception e) {
            log.warn("清除活动缓存失败: {}", e.getMessage());
        }
    }
}
