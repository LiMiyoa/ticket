package com.campus.ticket.activity.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.campus.ticket.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 校园活动。名额同时存在于数据库（最终一致）与 Redis（预扣、快速失败）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("activity")
public class Activity extends BaseEntity {

    /** 活动状态常量。 */
    public static final int STATUS_DRAFT = 0;
    public static final int STATUS_PENDING = 1;
    public static final int STATUS_PUBLISHED = 2;
    public static final int STATUS_REJECTED = 3;
    public static final int STATUS_OFFLINE = 4;

    private String title;

    private String coverUrl;

    /** 讲座 / 文艺 / 体育 / 志愿 / 竞赛 */
    private String category;

    private String location;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private Integer capacity;

    private Integer remaining;

    /** 1 热门（名额紧张，受诚信分门槛限制） */
    private Integer isHot;

    /** 报名所需最低诚信分 */
    private Integer minCredit;

    private String description;

    private Long organizerId;

    private String organizerName;

    /** 0 草稿 1 待审核 2 已发布 3 已驳回 4 已下架 */
    private Integer status;

    private String auditRemark;
}
