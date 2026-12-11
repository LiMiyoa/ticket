package com.campus.ticket.user.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 微信小程序登录凭证校验（code2Session）。
 * <p>未配置 appid/secret 时自动进入 mock 模式，方便本地联调与答辩演示。</p>
 */
@Slf4j
@Component
public class WxApiClient {

    private static final String CODE2SESSION_URL =
            "https://api.weixin.qq.com/sns/jscode2session"
                    + "?appid={appid}&secret={secret}&js_code={code}&grant_type=authorization_code";

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${ticket.wx.appid:}")
    private String appid;

    @Value("${ticket.wx.secret:}")
    private String secret;

    @Value("${ticket.wx.mock:true}")
    private boolean mock;

    public String code2OpenId(String code) {
        if (mock || !StringUtils.hasText(appid) || !StringUtils.hasText(secret)) {
            String openId = "mock_" + DigestUtils.md5DigestAsHex(code.getBytes(StandardCharsets.UTF_8)).substring(0, 16);
            log.info("[mock] wx code2session, code={}, openId={}", code, openId);
            return openId;
        }
        try {
            // 微信该接口返回 text/plain，直接按 JSON Map 取会抛 UnknownContentTypeException
            String raw = restTemplate.getForObject(CODE2SESSION_URL, String.class, appid, secret, code);
            if (!StringUtils.hasText(raw)) {
                return null;
            }
            Map<?, ?> body = objectMapper.readValue(raw, Map.class);
            Object errCode = body.get("errcode");
            if (errCode != null && !"0".equals(String.valueOf(errCode))) {
                log.warn("微信登录失败: errcode={}, errmsg={}", errCode, body.get("errmsg"));
                return null;
            }
            Object openId = body.get("openid");
            return openId == null ? null : String.valueOf(openId);
        } catch (Exception e) {
            // 不打印完整异常：RestTemplate 的异常消息可能带出 URL 中的 secret
            log.error("调用微信接口异常，请检查网络、appid/secret 或证书: {}", e.getClass().getSimpleName());
            return null;
        }
    }
}
