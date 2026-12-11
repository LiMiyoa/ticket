package com.campus.ticket.order.util;

import com.campus.ticket.common.api.Result;
import com.campus.ticket.common.api.ResultCode;
import com.campus.ticket.common.exception.BizException;
import lombok.extern.slf4j.Slf4j;

/**
 * 远程调用结果解包：把 Feign 返回的 Result 转成异常，从而让 Seata 全局事务回滚。
 * <p>使用 Sentinel fallback 后异常会被吞掉，必须显式检查业务码。</p>
 */
@Slf4j
public final class RemoteResults {

    private RemoteResults() {
    }

    public static <T> T unwrap(Result<T> result, String action) {
        if (result == null) {
            throw new BizException(ResultCode.REMOTE_ERROR, action + "：服务无响应");
        }
        if (!result.isSuccess()) {
            log.warn("远程调用失败，action={}, code={}, message={}", action, result.getCode(), result.getMessage());
            throw new BizException(result.getCode(), action + "：" + result.getMessage());
        }
        return result.getData();
    }
}
