package com.campus.ticket.order.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;

/**
 * 报名接口的 Sentinel 规则：
 * <ul>
 *   <li>QPS 限流：报名接口 100 QPS（防刷）</li>
 *   <li>熔断降级：报名链路 RT 超过 2s 且慢调用比例过半时熔断 10s，
 *       避免积分服务/活动服务抖动把 order-service 线程池拖垮</li>
 * </ul>
 */
@Slf4j
@Configuration
public class SentinelRuleConfig {

    @PostConstruct
    public void init() {
        List<FlowRule> flowRules = new ArrayList<>();
        FlowRule enrollFlow = new FlowRule("enroll");
        enrollFlow.setCount(100);
        enrollFlow.setGrade(RuleConstant.FLOW_GRADE_QPS);
        flowRules.add(enrollFlow);
        FlowRuleManager.loadRules(flowRules);

        List<DegradeRule> degradeRules = new ArrayList<>();
        degradeRules.add(new DegradeRule("enroll")
                .setGrade(RuleConstant.DEGRADE_GRADE_RT)
                .setCount(2000)
                .setSlowRatioThreshold(0.5)
                .setMinRequestAmount(5)
                .setStatIntervalMs(10000)
                .setTimeWindow(10));
        DegradeRuleManager.loadRules(degradeRules);

        log.info("Sentinel 规则装载完成：报名限流 100 QPS，RT>2s 慢调用比例 50% 熔断 10s");
    }
}
