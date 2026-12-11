package com.campus.ticket.order.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 电子票码单元测试：格式、签名、防篡改、随机性。
 */
@DisplayName("TicketCodeUtil 票码")
class TicketCodeUtilTest {

    private TicketCodeUtil util;

    @BeforeEach
    void setUp() {
        util = new TicketCodeUtil();
        ReflectionTestUtils.setField(util, "secret", "unit-test-ticket-hmac-secret");
    }

    @Test
    @DisplayName("票码为 CT + 10 位随机码 + 6 位签名，共 18 位")
    void generatedCodeHasExpectedFormat() {
        String code = util.generate();

        assertThat(code).hasSize(18).startsWith("CT");
        // 随机码去掉了易混淆的 I/O/0/1
        assertThat(code.substring(2, 12)).matches("[A-HJ-NP-Z2-9]{10}");
        // 签名是 HMAC-SHA256 的 Base64URL 前 6 位
        assertThat(code.substring(12)).matches("[A-Z0-9_-]{6}");
    }

    @Test
    @DisplayName("自己生成的票码能通过签名校验")
    void generatedCodeVerifies() {
        assertThat(util.verify(util.generate())).isTrue();
    }

    @Test
    @DisplayName("修改任意一位后签名校验失败，防止手工伪造票号")
    void tamperedCodeIsRejected() {
        String code = util.generate();
        char last = code.charAt(code.length() - 1);
        String tampered = code.substring(0, code.length() - 1) + (last == 'A' ? 'B' : 'A');

        assertThat(util.verify(tampered)).isFalse();
    }

    @Test
    @DisplayName("签名大小写不敏感（票码可能被人工输入）")
    void signatureIsCaseInsensitive() {
        String code = util.generate();
        String lower = code.substring(0, 12) + code.substring(12).toLowerCase();

        assertThat(util.verify(lower)).isTrue();
    }

    @Test
    @DisplayName("长度不对、前缀不对、空值都判为无效")
    void malformedCodeIsRejected() {
        assertThat(util.verify(null)).isFalse();
        assertThat(util.verify("")).isFalse();
        assertThat(util.verify("CT123")).isFalse();
        assertThat(util.verify("XXABCDEFGHIJ123456")).isFalse();
    }

    @Test
    @DisplayName("不同密钥签发的票码互不认可（换密钥即失效）")
    void codeFromAnotherSecretIsRejected() {
        TicketCodeUtil another = new TicketCodeUtil();
        ReflectionTestUtils.setField(another, "secret", "another-secret");

        assertThat(util.verify(another.generate())).isFalse();
    }

    @Test
    @DisplayName("大批量生成不重复")
    void generatedCodesAreUnique() {
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            codes.add(util.generate());
        }

        assertThat(codes).hasSize(1000);
    }
}
