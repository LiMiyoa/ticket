package com.campus.ticket.activity.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.time.LocalDateTime;

@Data
public class ActivityCreateRequest {

    @NotBlank(message = "活动标题不能为空")
    @Size(max = 128, message = "标题过长")
    private String title;

    @Size(max = 255)
    private String coverUrl;

    @NotBlank(message = "活动分类不能为空")
    private String category;

    @NotBlank(message = "活动地点不能为空")
    private String location;

    @NotNull(message = "开始时间不能为空")
    private LocalDateTime startTime;

    @NotNull(message = "结束时间不能为空")
    private LocalDateTime endTime;

    @NotNull(message = "活动名额不能为空")
    @Min(value = 1, message = "名额至少为 1")
    private Integer capacity;

    /** 是否热门活动，默认否。 */
    private Boolean hot;

    /** 报名最低诚信分，默认 0。 */
    @Min(value = 0, message = "诚信分门槛不能为负")
    private Integer minCredit;

    @Size(max = 2000, message = "活动详情过长")
    private String description;
}
