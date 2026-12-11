package com.campus.ticket.order.client;

import com.campus.ticket.common.api.Result;
import com.campus.ticket.order.client.fallback.CreditClientFallbackFactory;
import com.campus.ticket.order.dto.CreditChangeDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 诚信积分服务内部接口，全部在 Seata 全局事务中作为分支事务调用。
 */
@FeignClient(name = "credit-service", path = "/inner/credit",
        fallbackFactory = CreditClientFallbackFactory.class)
public interface CreditClient {

    @PostMapping("/deduct")
    Result<Integer> deduct(@RequestBody CreditChangeDTO request);

    @PostMapping("/refund")
    Result<Integer> refund(@RequestBody CreditChangeDTO request);

    @PostMapping("/penalty")
    Result<Integer> penalty(@RequestBody CreditChangeDTO request);

    @GetMapping("/account/{userId}")
    Result<Integer> score(@PathVariable("userId") Long userId);
}
