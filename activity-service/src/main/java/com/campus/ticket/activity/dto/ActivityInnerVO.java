package com.campus.ticket.activity.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 服务间调用返回的活动信息（order-service 使用）。
 */
@Data
public class ActivityInnerVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String title;
    private String location;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer capacity;
    private Integer remaining;
    private Integer isHot;
    private Integer minCredit;
    private Integer status;
    private Long organizerId;
}
