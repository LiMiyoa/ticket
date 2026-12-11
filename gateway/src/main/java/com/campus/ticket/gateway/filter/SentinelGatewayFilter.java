package com.campus.ticket.gateway.filter;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.campus.ticket.common.api.Result;
import com.campus.ticket.common.api.ResultCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 网关限流（Sentinel 核心 API）：按一级路径做 QPS 限流，超限直接返回 429。
 */
@Component
public class SentinelGatewayFilter implements GlobalFilter, Ordered {

    private static final String RESOURCE_PREFIX = "gateway:";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @PostConstruct
    public void initRules() {
        List<FlowRule> rules = new ArrayList<>();
        rules.add(rule("/api/activity", 500));
        rules.add(rule("/api/order", 300));
        rules.add(rule("/api/user", 300));
        rules.add(rule("/api/credit", 300));
        FlowRuleManager.loadRules(rules);
    }

    private FlowRule rule(String resource, double qps) {
        FlowRule flowRule = new FlowRule(RESOURCE_PREFIX + resource);
        flowRule.setCount(qps);
        flowRule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        flowRule.setLimitApp("default");
        return flowRule;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = normalize(exchange.getRequest().getURI().getPath());
        Entry entry;
        try {
            entry = SphU.entry(RESOURCE_PREFIX + path);
        } catch (BlockException e) {
            return tooManyRequests(exchange);
        }
        return chain.filter(exchange).doFinally(signal -> entry.exit());
    }

    private String normalize(String path) {
        if (path == null || path.isEmpty()) {
            return "/";
        }
        String[] parts = path.split("/");
        if (parts.length >= 3) {
            return "/" + parts[1] + "/" + parts[2];
        }
        return path;
    }

    private Mono<Void> tooManyRequests(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(Result.fail(ResultCode.SERVICE_BUSY, "请求过于频繁，请稍后重试"));
        } catch (JsonProcessingException e) {
            bytes = "{\"code\":5001}".getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -200;
    }
}
