package com.campus.ticket.credit.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.campus.ticket.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 诚信积分流水，每笔变动都落库，可追溯、可申诉。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("credit_log")
public class CreditLog extends BaseEntity {

    public static final String BIZ_INIT = "INIT";
    public static final String BIZ_ENROLL = "ENROLL";
    public static final String BIZ_CANCEL_REFUND = "CANCEL_REFUND";
    public static final String BIZ_CHECKIN_REFUND = "CHECKIN_REFUND";
    public static final String BIZ_NO_SHOW_PENALTY = "NO_SHOW_PENALTY";

    private Long userId;

    /** 变动值：负数为扣减，正数为返还。 */
    private Integer changeAmount;

    /** 变动后余额。 */
    private Integer balance;

    private String bizType;

    private Long refOrderId;

    private String remark;
}
