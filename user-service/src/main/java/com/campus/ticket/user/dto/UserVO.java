package com.campus.ticket.user.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class UserVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String nickname;
    private String avatar;
    private String realName;
    private String studentNo;
    private String phone;
    private Integer certStatus;
    private Integer status;
    private String certRemark;
    private List<String> roles;
}
