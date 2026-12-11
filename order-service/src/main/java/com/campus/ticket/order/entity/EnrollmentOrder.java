package com.campus.ticket.order.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.campus.ticket.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 报名订单（即电子票）。活动信息做了快照，避免活动变更影响已发出的票据。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("enrollment_order")
public class EnrollmentOrder extends BaseEntity {

    public static final String STATUS_PENDING = "PENDING_CHECKIN";
    public static final String STATUS_CHECKED = "CHECKED_IN";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_NO_SHOW = "NO_SHOW";

    /** 报名时扣除的履约保证金分值。 */
    public static final int CREDIT_COST = 5;

    private String orderNo;

    private Long activityId;

    private Long userId;

    /* ---------- 活动快照 ---------- */
    private String activityTitle;

    private LocalDateTime activityStartTime;

    private LocalDateTime activityEndTime;

    private String activityLocation;

    /* ---------- 票据 ---------- */
    private String status;

    private String ticketCode;

    private Integer creditCost;

    private LocalDateTime checkedAt;

    private Long checkinBy;

    private LocalDateTime cancelTime;

    private String remark;
}
