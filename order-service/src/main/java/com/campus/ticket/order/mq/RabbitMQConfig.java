package com.campus.ticket.order.mq;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.CustomExchange;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * RabbitMQ 延迟消息配置。
 * <p>使用 rabbitmq_delayed_message_exchange 插件（docker-compose 已开启），
 * 相比「TTL + 死信」方案更直观：设置 x-delay 即可在指定毫秒后投递。</p>
 */
@Configuration
public class RabbitMQConfig {

    public static final String DELAY_EXCHANGE = "campus.order.delay.exchange";
    public static final String DELAY_QUEUE = "campus.order.delay.queue";
    public static final String DELAY_ROUTING_KEY = "order.delay";
    public static final String DLX_EXCHANGE = "campus.order.dlx.exchange";
    public static final String DLQ = "campus.order.dlq";

    @Bean
    public CustomExchange orderDelayExchange() {
        Map<String, Object> args = new HashMap<>();
        args.put("x-delayed-type", "direct");
        return new CustomExchange(DELAY_EXCHANGE, "x-delayed-message", true, false, args);
    }

    @Bean
    public Queue orderDelayQueue() {
        return QueueBuilder.durable(DELAY_QUEUE)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey("order.dlq")
                .build();
    }

    @Bean
    public Binding orderDelayBinding() {
        return BindingBuilder.bind(orderDelayQueue())
                .to(orderDelayExchange())
                .with(DELAY_ROUTING_KEY)
                .noargs();
    }

    @Bean
    public Queue orderDlq() {
        return QueueBuilder.durable(DLQ).build();
    }

    /**
     * 死信交换机必须先声明为 Bean，否则 {@link RabbitAdmin} 只会声明 Binding，
     * 启动时会报 404 NOT_FOUND: no exchange 'campus.order.dlx.exchange'，死信无法路由。
     */
    @Bean
    public DirectExchange orderDlxExchange() {
        return new DirectExchange(DLX_EXCHANGE, true, false);
    }

    @Bean
    public Binding orderDlqBinding(DirectExchange orderDlxExchange) {
        return BindingBuilder.bind(orderDlq())
                .to(orderDlxExchange)
                .with("order.dlq");
    }

    @Bean
    public MessageConverter jacksonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * 自定义 RabbitAdmin：声明失败（例如未安装延迟消息插件）只记日志，不影响服务启动。
     * 配套配置 spring.rabbitmq.dynamic=false，避免 Boot 再创建默认的 RabbitAdmin。
     */
    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        RabbitAdmin admin = new RabbitAdmin(connectionFactory);
        admin.setIgnoreDeclarationExceptions(true);
        admin.setAutoStartup(true);
        return admin;
    }
}
