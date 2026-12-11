package com.campus.ticket.order.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;

@Data
public class EnrollRequest {

    @NotNull(message = "活动 id 不能为空")
    private Long activityId;
}
