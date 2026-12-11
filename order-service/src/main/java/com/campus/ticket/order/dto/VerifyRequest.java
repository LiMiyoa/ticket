package com.campus.ticket.order.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;

@Data
public class VerifyRequest {

    /** 票据码（可由小程序扫码得到，也可手动输入）。 */
    @NotBlank(message = "票据码不能为空")
    private String ticketCode;
}
