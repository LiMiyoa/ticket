package com.campus.ticket.activity.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class ActivityVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String title;
    private String coverUrl;
    private String category;
    private String location;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer capacity;
    private Integer remaining;
    private Integer isHot;
    private Integer minCredit;
    private String description;
    private Long organizerId;
    private String organizerName;
    private Integer status;
    private String auditRemark;
    private String statusText;

    /** 是否已满员，前端直接使用。 */
    public Boolean getFull() {
        return remaining != null && remaining <= 0;
    }
}
