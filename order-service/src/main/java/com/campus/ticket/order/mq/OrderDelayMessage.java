package com.campus.ticket.order.mq;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 延迟消息体。只用基本类型，避免 JSON 序列化对 Java 8 时间类型的依赖。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderDelayMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 活动开始前 30 分钟提醒。 */
    public static final String TYPE_REMIND = "REMIND";
    /** 活动结束后 1 小时判定爽约。 */
    public static final String TYPE_NO_SHOW = "NO_SHOW";

    private Long orderId;
    private Long activityId;
    private Long userId;
    private String type;
    private String title;
    private Long startAtMillis;
}
