package com.campus.ticket.activity.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRuleManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;

/**
 * 启动时装载 Sentinel 规则（不依赖 Dashboard，保证演示环境开箱即用）。
 * <p>也可以在 Sentinel Dashboard 上动态调整，规则会以 Dashboard 为准。</p>
 */
@Slf4j
@Configuration
public class SentinelRuleConfig {

    @PostConstruct
    public void init() {
        List<ParamFlowRule> paramRules = new ArrayList<>();
        // 热点参数限流：同一个 activityId 每秒最多 50 次详情查询
        ParamFlowRule detailRule = new ParamFlowRule("activityDetail")
                .setParamIdx(0)
                .setCount(50);
        paramRules.add(detailRule);
        ParamFlowRuleManager.loadRules(paramRules);

        List<DegradeRule> degradeRules = new ArrayList<>();
        // 列表接口慢调用比例过高时熔断 10 秒
        degradeRules.add(new DegradeRule("activityList")
                .setGrade(RuleConstant.DEGRADE_GRADE_RT)
                .setCount(1000)
                .setSlowRatioThreshold(0.6)
                .setMinRequestAmount(10)
                .setStatIntervalMs(10000)
                .setTimeWindow(10));
        DegradeRuleManager.loadRules(degradeRules);

        log.info("Sentinel 规则装载完成：热点参数 {} 条，熔断 {} 条", paramRules.size(), degradeRules.size());
    }
}
