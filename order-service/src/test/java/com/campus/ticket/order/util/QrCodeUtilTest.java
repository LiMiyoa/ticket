package com.campus.ticket.order.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("QrCodeUtil 二维码")
class QrCodeUtilTest {

    private final QrCodeUtil util = new QrCodeUtil();

    @Test
    @DisplayName("输出 data URI，内容是可被小程序 image 组件识别的 PNG")
    void returnsPngDataUri() {
        String dataUri = util.toBase64Png("CTABCDEFGHIJ123456", 240);

        assertThat(dataUri).startsWith("data:image/png;base64,");
        byte[] png = Base64.getDecoder().decode(dataUri.substring("data:image/png;base64,".length()));
        assertThat(png).hasSizeGreaterThan(100);
        assertThat(png[0] & 0xFF).isEqualTo(0x89);
        assertThat(png[1] & 0xFF).isEqualTo(0x50);
        assertThat(png[2] & 0xFF).isEqualTo(0x4E);
        assertThat(png[3] & 0xFF).isEqualTo(0x47);
    }

    @Test
    @DisplayName("不同票码生成不同二维码")
    void differentContentProducesDifferentImage() {
        String a = util.toBase64Png("CTAAAAAAAAAA111111", 120);
        String b = util.toBase64Png("CTBBBBBBBBBB222222", 120);

        assertThat(a).isNotEqualTo(b);
    }
}
