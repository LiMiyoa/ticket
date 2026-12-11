package com.campus.ticket.order.mq;

import com.campus.ticket.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 延迟消息消费者。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderDelayConsumer {

    private final OrderService orderService;

    @RabbitListener(queues = RabbitMQConfig.DELAY_QUEUE)
    public void onDelayMessage(OrderDelayMessage message) {
        log.info("收到延迟消息: type={}, orderId={}, activityId={}",
                message.getType(), message.getOrderId(), message.getActivityId());
        if (OrderDelayMessage.TYPE_REMIND.equals(message.getType())) {
            // 演示项目这里只落日志；接入真实环境可调用微信订阅消息推送
            log.info("【签到提醒】用户 {} 报名的《{}》即将开始",
                    message.getUserId(), message.getTitle());
            return;
        }
        if (OrderDelayMessage.TYPE_NO_SHOW.equals(message.getType())) {
            orderService.judgeNoShowByOrder(message.getOrderId());
        }
    }
}
