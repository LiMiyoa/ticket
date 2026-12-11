package com.campus.ticket.credit.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class CreditAccountVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;
    private Integer score;
    /** 优秀 / 良好 / 一般 / 受限 */
    private String level;
    private String levelText;
    /** 低于该分值不能报名热门活动 */
    private Integer hotActivityThreshold;
}
