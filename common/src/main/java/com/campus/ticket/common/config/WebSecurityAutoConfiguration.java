package com.campus.ticket.common.config;

import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.security.HeaderAuthenticationFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import javax.servlet.http.HttpServletResponse;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 各业务服务的 Spring Security 装配：
 * <ul>
 *   <li>无状态（STATELESS），不使用 Session、表单登录、Basic 认证</li>
 *   <li>请求放行，真正的权限判断交给 {@code @PreAuthorize}（方法级鉴权）</li>
 *   <li>身份来自网关透传的请求头（{@link HeaderAuthenticationFilter}）</li>
 * </ul>
 * 网关已经校验过 JWT，服务内只做「角色是否足够」的判断，避免重复解析 token。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(name = "org.springframework.security.config.annotation.web.builders.HttpSecurity")
public class WebSecurityAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    public SecurityFilterChain campusSecurityFilterChain(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
        http.csrf().disable()
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                .and()
                .authorizeRequests().anyRequest().permitAll()
                .and()
                .httpBasic().disable()
                .formLogin().disable()
                .logout().disable()
                .exceptionHandling()
                .authenticationEntryPoint((request, response, e) ->
                        writeJson(response, objectMapper, HttpServletResponse.SC_UNAUTHORIZED, ResultCode.UNAUTHORIZED))
                .accessDeniedHandler((request, response, e) ->
                        writeJson(response, objectMapper, HttpServletResponse.SC_FORBIDDEN, ResultCode.FORBIDDEN))
                .and()
                .addFilterBefore(new HeaderAuthenticationFilter(), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private static void writeJson(HttpServletResponse response, ObjectMapper objectMapper,
                                  int status, ResultCode resultCode) throws java.io.IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", resultCode.getCode());
        body.put("message", resultCode.getMessage());
        body.put("data", null);
        body.put("timestamp", System.currentTimeMillis());
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
