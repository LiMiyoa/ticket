package com.campus.ticket.order.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

/**
 * 与 credit-service `/inner/credit/*` 请求体保持一致。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreditChangeDTO {

    public static final String BIZ_ENROLL = "ENROLL";
    public static final String BIZ_CANCEL_REFUND = "CANCEL_REFUND";
    public static final String BIZ_CHECKIN_REFUND = "CHECKIN_REFUND";
    public static final String BIZ_NO_SHOW_PENALTY = "NO_SHOW_PENALTY";

    @NotNull
    private Long userId;

    @NotNull
    @Min(1)
    private Integer amount;

    private String bizType;

    private Long refOrderId;

    private String remark;
}
