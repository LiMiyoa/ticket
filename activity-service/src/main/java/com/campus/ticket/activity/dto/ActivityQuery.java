package com.campus.ticket.activity.dto;

import lombok.Data;

@Data
public class ActivityQuery {

    private long page = 1;

    private long size = 10;

    private String category;

    private String keyword;

    /** 只查热门 */
    private Boolean hot;

    private Long organizerId;

    private Integer status;
}
