package com.campus.ticket.order.util;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 电子票编码：CT + 10 位随机码 + 6 位 HMAC 签名，共 18 位。
 * <p>签名让票据无法被随手伪造；核销时仍以数据库记录为准。</p>
 */
@Component
public class TicketCodeUtil {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final String PREFIX = "CT";
    private static final int RANDOM_LEN = 10;
    private static final int SIGN_LEN = 6;
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final SecureRandom random = new SecureRandom();

    @Value("${ticket.ticket.secret:}")
    private String secret;

    @PostConstruct
    public void init() {
        if (!StringUtils.hasText(secret)) {
            throw new IllegalStateException(
                    "票据 HMAC 密钥未配置：请设置环境变量 TICKET_SECRET（或 ticket.ticket.secret）");
        }
    }

    public String generate() {
        StringBuilder sb = new StringBuilder(PREFIX);
        for (int i = 0; i < RANDOM_LEN; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        String payload = sb.toString();
        return payload + sign(payload);
    }

    public boolean verify(String code) {
        if (code == null) {
            return false;
        }
        // 小程序输入/扫码可能带空格或小写，统一成大写并去空白
        code = code.replaceAll("\\s+", "").toUpperCase();
        if (!StringUtils.hasText(code) || code.length() != PREFIX.length() + RANDOM_LEN + SIGN_LEN) {
            return false;
        }
        String payload = code.substring(0, PREFIX.length() + RANDOM_LEN);
        String sign = code.substring(PREFIX.length() + RANDOM_LEN);
        return sign(payload).equalsIgnoreCase(sign);
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
            return encoded.substring(0, SIGN_LEN).toUpperCase();
        } catch (Exception e) {
            throw new IllegalStateException("生成票据签名失败", e);
        }
    }
}
