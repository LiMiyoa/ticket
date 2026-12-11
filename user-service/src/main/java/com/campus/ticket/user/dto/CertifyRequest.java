package com.campus.ticket.user.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Data
public class CertifyRequest {

    @NotBlank(message = "真实姓名不能为空")
    @Size(max = 32, message = "真实姓名过长")
    private String realName;

    @NotBlank(message = "学号不能为空")
    @Size(max = 32, message = "学号过长")
    private String studentNo;

    @Size(max = 20, message = "手机号过长")
    private String phone;
}
