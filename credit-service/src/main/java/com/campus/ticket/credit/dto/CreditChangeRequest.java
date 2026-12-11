package com.campus.ticket.credit.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

/**
 * 积分变动请求（服务间调用）。
 */
@Data
public class CreditChangeRequest {

    @NotNull(message = "userId 不能为空")
    private Long userId;

    @NotNull(message = "变动分值不能为空")
    @Min(value = 1, message = "变动分值必须大于 0")
    private Integer amount;

    /** ENROLL / CANCEL_REFUND / CHECKIN_REFUND / NO_SHOW_PENALTY */
    @NotBlank(message = "业务类型不能为空")
    private String bizType;

    private Long refOrderId;

    private String remark;
}
