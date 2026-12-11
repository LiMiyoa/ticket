package com.campus.ticket.user.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;

@Data
public class WxLoginRequest {

    /** wx.login() 返回的临时 code。 */
    @NotBlank(message = "code 不能为空")
    private String code;

    /** 可选：昵称。 */
    private String nickname;

    /** 可选：头像。 */
    private String avatar;
}
