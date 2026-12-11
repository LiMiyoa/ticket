package com.campus.ticket.common.seata;

import com.campus.ticket.common.security.HeaderConst;
import io.seata.core.context.RootContext;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * Seata 分支事务 XID 透传。
 * <p>order-service 作为 TM 发起全局事务，OpenFeign 调用时把当前 XID 放进 {@code TX_XID} 请求头；
 * activity-service / credit-service 作为 RM 在本过滤器里绑定 XID，
 * 之后被 DataSourceProxy 拦截的本地 SQL 才会注册为分支事务。</p>
 */
public class XidFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String xid = request.getHeader(HeaderConst.TX_XID);
        boolean bound = false;
        if (StringUtils.hasText(xid) && RootContext.getXID() == null) {
            RootContext.bind(xid);
            bound = true;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            if (bound) {
                RootContext.unbind();
            }
        }
    }
}
