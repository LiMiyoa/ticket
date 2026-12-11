package com.campus.ticket.common.config;

import com.campus.ticket.common.jwt.JwtProperties;
import com.campus.ticket.common.jwt.JwtUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.charset.StandardCharsets;

/**
 * 所有微服务（含网关）都需要 JwtUtil。
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
public class JwtAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public JwtUtil jwtUtil(JwtProperties properties) {
        String secret = properties.getSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "JWT 密钥未配置或长度不足 32 字节：请设置环境变量 JWT_SECRET（或 ticket.jwt.secret），生产环境请使用强随机密钥");
        }
        return new JwtUtil(secret, properties.getExpireSeconds(), properties.getIssuer());
    }
}
