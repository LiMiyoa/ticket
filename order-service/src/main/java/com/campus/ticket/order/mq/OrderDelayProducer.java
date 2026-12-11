package com.campus.ticket.order.mq;

import com.campus.ticket.order.entity.EnrollmentOrder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 延迟消息生产者：
 * <ul>
 *   <li>活动开始前 30 分钟：提醒用户到场</li>
 *   <li>活动结束后 1 小时：触发爽约判定</li>
 * </ul>
 * 消息发送失败不影响主流程（已入库的订单由定时/手动补偿兜底）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderDelayProducer {

    private static final long REMIND_AHEAD_MINUTES = 30;
    private static final long NO_SHOW_DELAY_MINUTES = 60;

    private final RabbitTemplate rabbitTemplate;

    public void sendRemind(EnrollmentOrder order) {
        if (order.getActivityStartTime() == null) {
            log.warn("订单缺少活动开始时间快照，跳过提醒消息, orderId={}", order.getId());
            return;
        }
        LocalDateTime remindAt = order.getActivityStartTime().minusMinutes(REMIND_AHEAD_MINUTES);
        long delay = Duration.between(LocalDateTime.now(), remindAt).toMillis();
        if (delay <= 0) {
            log.debug("活动即将开始，跳过提醒消息, orderId={}", order.getId());
            return;
        }
        send(order, OrderDelayMessage.TYPE_REMIND, delay);
    }

    public void sendNoShow(EnrollmentOrder order) {
        if (order.getActivityEndTime() == null) {
            log.warn("订单缺少活动结束时间快照，跳过爽约判定消息, orderId={}", order.getId());
            return;
        }
        LocalDateTime judgeAt = order.getActivityEndTime().plusMinutes(NO_SHOW_DELAY_MINUTES);
        long delay = Math.max(Duration.between(LocalDateTime.now(), judgeAt).toMillis(), 0L);
        send(order, OrderDelayMessage.TYPE_NO_SHOW, delay);
    }

    private void send(EnrollmentOrder order, String type, long delayMillis) {
        OrderDelayMessage message = new OrderDelayMessage(order.getId(), order.getActivityId(), order.getUserId(),
                type, order.getActivityTitle(),
                order.getActivityStartTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        try {
            MessagePostProcessor processor = msg -> {
                // 插件延迟上限为 int 毫秒（约 24.8 天）
                msg.getMessageProperties().setHeader("x-delay", (int) Math.min(delayMillis, Integer.MAX_VALUE));
                return msg;
            };
            rabbitTemplate.convertAndSend(RabbitMQConfig.DELAY_EXCHANGE, RabbitMQConfig.DELAY_ROUTING_KEY,
                    message, processor);
            log.info("发送延迟消息 type={}, orderId={}, delay={}ms", type, order.getId(), delayMillis);
        } catch (AmqpException e) {
            log.error("发送延迟消息失败 type={}, orderId={}", type, order.getId(), e);
        }
    }
}
