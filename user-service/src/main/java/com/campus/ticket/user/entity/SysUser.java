package com.campus.ticket.user.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.campus.ticket.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 平台用户。支持微信小程序登录与演示用账号登录。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUser extends BaseEntity {

    /** 微信 openid，账号登录用户为 null。 */
    private String openId;

    private String username;

    private String password;

    private String nickname;

    private String avatar;

    private String realName;

    private String studentNo;

    private String phone;

    /** 0 未认证 1 待审核 2 已认证 3 已驳回 */
    private Integer certStatus;

    /** 1 正常 0 禁用 */
    private Integer status;

    /** 认证驳回原因 */
    private String certRemark;
}
