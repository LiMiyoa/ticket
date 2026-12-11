package com.campus.ticket.common.jwt;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 配置，网关与 user-service 共用同一份密钥。
 */
@Data
@ConfigurationProperties(prefix = "ticket.jwt")
public class JwtProperties {

    /** HS256 密钥，长度必须 >= 32 字节。通过环境变量 JWT_SECRET 注入，未配置时启动失败。 */
    private String secret = "";

    /** 过期时间（秒），默认 7 天。 */
    private long expireSeconds = 604800L;

    private String issuer = "campus-ticket-platform";

    /** 请求头名称。 */
    private String header = "Authorization";

    /** Token 前缀。 */
    private String prefix = "Bearer ";
}
