package com.campus.ticket.order.config;

import com.campus.ticket.common.security.HeaderConst;
import feign.RequestInterceptor;
import io.seata.core.context.RootContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/**
 * Feign 拦截器：把当前 Seata 全局事务 XID 透传给下游服务。
 * <p>下游的 XidFilter 绑定 XID 后，其本地 SQL 才会注册为分支事务。</p>
 */
@Configuration
public class FeignConfig {

    @Bean
    public RequestInterceptor seataXidRequestInterceptor() {
        return template -> {
            String xid = RootContext.getXID();
            if (StringUtils.hasText(xid)) {
                template.header(HeaderConst.TX_XID, xid);
            }
        };
    }
}
