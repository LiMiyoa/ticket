package com.campus.ticket.common.config;

import com.campus.ticket.common.seata.XidFilter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * 仅在类路径存在 Seata 且为 Servlet 应用时装配 XID 过滤器。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(name = "io.seata.core.context.RootContext")
public class SeataXidAutoConfiguration {

    @Bean
    public FilterRegistrationBean<XidFilter> xidFilterRegistration() {
        FilterRegistrationBean<XidFilter> registration = new FilterRegistrationBean<>(new XidFilter());
        registration.addUrlPatterns("/*");
        registration.setName("seataXidFilter");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        return registration;
    }
}
