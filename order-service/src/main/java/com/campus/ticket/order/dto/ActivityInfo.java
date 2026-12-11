package com.campus.ticket.order.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 与 activity-service `/inner/activity/{id}` 返回结构保持一致。
 */
@Data
public class ActivityInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String title;
    private String location;
    private java.time.LocalDateTime startTime;
    private java.time.LocalDateTime endTime;
    private Integer capacity;
    private Integer remaining;
    private Integer isHot;
    private Integer minCredit;
    private Integer status;
    private Long organizerId;
}
