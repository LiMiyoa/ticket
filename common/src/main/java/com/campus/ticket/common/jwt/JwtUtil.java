package com.campus.ticket.common.jwt;

import com.campus.ticket.common.security.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

/**
 * JWT 工具：user-service 签发，gateway 校验，其余服务只信任网关透传的请求头。
 */
public class JwtUtil {

    private static final String CLAIM_USERNAME = "username";
    private static final String CLAIM_NICKNAME = "nickname";
    private static final String CLAIM_ROLES = "roles";

    private final SecretKey secretKey;
    private final long expireSeconds;
    private final String issuer;

    public JwtUtil(String secret, long expireSeconds, String issuer) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireSeconds = expireSeconds;
        this.issuer = issuer;
    }

    public String generate(Long userId, String username, String nickname, List<String> roles) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setIssuer(issuer)
                .setSubject(String.valueOf(userId))
                .claim(CLAIM_USERNAME, username)
                .claim(CLAIM_NICKNAME, nickname)
                .claim(CLAIM_ROLES, roles == null ? "" : String.join(",", roles))
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + expireSeconds * 1000L))
                .signWith(secretKey, SignatureAlgorithm.HS256)
                .compact();
    }

    /**
     * 解析并校验 token。
     *
     * @return 登录用户；token 非法/过期时返回 null
     */
    public LoginUser parse(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(secretKey)
                    .requireIssuer(issuer)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
            LoginUser user = new LoginUser();
            user.setUserId(Long.valueOf(claims.getSubject()));
            user.setUsername(claims.get(CLAIM_USERNAME, String.class));
            user.setNickname(claims.get(CLAIM_NICKNAME, String.class));
            String roles = claims.get(CLAIM_ROLES, String.class);
            List<String> roleList = new ArrayList<>();
            if (roles != null && !roles.isEmpty()) {
                roleList.addAll(Arrays.asList(roles.split(",")));
            }
            user.setRoles(roleList);
            return user;
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    public long getExpireSeconds() {
        return expireSeconds;
    }
}
