package com.campus.ticket.order.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class OrderVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String orderNo;
    private Long activityId;
    private Long userId;
    private String activityTitle;
    private LocalDateTime activityStartTime;
    private LocalDateTime activityEndTime;
    private String activityLocation;
    private String status;
    private String statusText;
    private String ticketCode;
    private Integer creditCost;
    private LocalDateTime checkedAt;
    private LocalDateTime cancelTime;
    private LocalDateTime createTime;
    /** 是否可取消（用于小程序按钮置灰） */
    private Boolean cancelable;
}
