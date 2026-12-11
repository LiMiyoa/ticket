package com.campus.ticket.common.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("统一响应结构")
class ResultTest {

    @Test
    @DisplayName("成功响应 code=0，并保留数据与自定义提示")
    void successCarriesDataAndMessage() {
        Result<String> result = Result.ok("ticket-001", "报名成功");

        assertThat(result.getCode()).isZero();
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData()).isEqualTo("ticket-001");
        assertThat(result.getMessage()).isEqualTo("报名成功");
        assertThat(result.getTimestamp()).isPositive();
    }

    @Test
    @DisplayName("失败响应使用业务码，data 为空")
    void failUsesBusinessCode() {
        Result<Void> result = Result.fail(ResultCode.CREDIT_NOT_ENOUGH);

        assertThat(result.getCode()).isEqualTo(3001);
        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).isEqualTo("诚信积分不足");
        assertThat(result.getData()).isNull();
    }
}
