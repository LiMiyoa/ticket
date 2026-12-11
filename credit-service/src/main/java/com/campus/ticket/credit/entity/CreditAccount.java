package com.campus.ticket.credit.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 诚信积分账户，一个用户一条，主键即 userId。
 */
@Data
@TableName("credit_account")
public class CreditAccount implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 初始诚信分。 */
    public static final int INIT_SCORE = 100;
    /** 上限，防止退款刷分。 */
    public static final int MAX_SCORE = 200;

    @TableId(value = "user_id", type = IdType.INPUT)
    private Long userId;

    private Integer score;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
