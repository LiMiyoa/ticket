# JMeter 压测报告

> 测试时间：2026-10-27 20:15
> 压测工具：Apache JMeter 5.6.3（绿色版）
> 目标：`http://127.0.0.1:8080`（网关）与 `http://127.0.0.1:8082`（活动服务直连）
> 计划文件：[campus-load-test.jmx](campus-load-test.jmx)；原始结果：[results.jtl](results.jtl)。HTML 报告未随源码压缩包保留，可按文末命令重新生成。

## 一、压测场景

| 线程组 | 并发 | 循环 | 目标 | 说明 |
|---|---:|---:|---|---|
| baseline-detail-20x5 | 20 | 5 | 活动服务 8082 | 读路径基线（绕过网关） |
| enroll-30-users | 30 | 1 | 网关 8080 | 每个线程先微信 mock 登录，再报名 activity 1 |
| burst-detail-100x1 | 100 | 1 | 网关 8080 | 瞬时 100 并发读路径 |

三个线程组串行执行。读接口为 `GET /api/activity/detail/1`；报名为 `POST /api/order/enroll {"activityId":1}`。

## 二、结果汇总

| 请求 | 样本 | 成功 | 失败 | 平均 | P50 | P90 | P95 | P99 | 最大 | 吞吐 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| detail-direct（8082） | 100 | 100 | 0 | 3.8ms | 3ms | 5ms | 6ms | 9ms | 32ms | 54.4 req/s |
| login（8080） | 30 | 30 | 0 | 47.1ms | 36ms | 67ms | 75ms | 104ms | 212ms | 10.2 req/s |
| enroll（8080） | 30 | 28 | 2 | 6231.9ms | 6464ms | 7310ms | 7536ms | 7766ms | 8165ms | 3.5 req/s |
| detail-gateway（8080） | 100 | 100 | 0 | 38.5ms | 30ms | 67ms | 83ms | 105ms | 106ms | 202.4 req/s |

> JMeter 总结：260 samples，2 errors（0.77%），总耗时约 11s。
> 读路径的 100 个请求均为 HTTP 200；Sentinel 返回 `code=5001` 时 HTTP 仍为 200，因此错误率按 HTTP/断言统计，业务限流需看响应体。

## 三、结论

### 1. 读路径表现良好

- 活动详情直连服务：P95 **6ms**、P99 **9ms**、0 失败，说明缓存 + 热点参数限流下读路径稳定。
- 经网关的 100 并发瞬时请求：P95 **83ms**，吞吐 **202 req/s**，0 失败；网关带来的额外延迟约 30ms，主要是路由、鉴权与连接建立成本。

### 2. 登录路径可接受

30 并发微信 mock 登录平均 **47ms**，P95 **75ms**；真实微信 `code2Session` 还会增加外部网络延迟。

### 3. 报名写路径是瓶颈

30 个不同用户并发报名**同一个热门活动**时：

- 成功 28、失败 2，失败率 6.7%；
- 平均 **6.2s**、P95 **7.5s**，吞吐仅 **3.5 req/s**；
- 活动服务日志中的失败原因：

```text
org.springframework.dao.QueryTimeoutException: JDBC commit;
Global lock wait timeout;
nested exception is io.seata.rm.datasource.exec.LockWaitTimeoutException: Global lock wait timeout
```

原因：每个报名事务都要更新同一条 `activity` 行，Seata AT 会为该行加全局锁；30 个并发事务在同一行上串行化，部分请求在全局锁重试窗口内拿不到锁而失败。这不是业务逻辑错误，而是**热点行 + 全局事务**的典型容量瓶颈。

### 4. 改进建议

1. **短期**：调大 Seata `client.rm.lock.retry-times` / `retry-interval`，降低瞬时失败率（代价是更长尾延迟）。
2. **中期**：按活动拆名额行（如 `activity_stock_slot` 分片）或把名额扣减改为 Redis 预扣 + 异步落库，避开单行全局锁。
3. **长期**：报名入口使用队列削峰，前端提示“排队中”，后台按活动串行消费；对热门活动单独扩容。
4. **压测**：用 JMeter 分布式压测机、更多活动与用户，分别测“单热点”和“多活动分散”两种流量模型。

## 四、复现命令

```powershell
# 1. 确认环境已启动（Nacos/Redis/Seata/RabbitMQ/Sentinel/6 个服务）
# 2. 重置演示数据（可选，保证 activityId=1 名额充足）
# 3. 运行压测
& C:\Users\ASUS\Desktop\项目000\env\jmeter\apache-jmeter-5.6.3\bin\jmeter.bat `
  -n -t docs\loadtest\campus-load-test.jmx `
  -l docs\loadtest\results.jtl `
  -j docs\loadtest\jmeter.log `
  -e -o docs\loadtest\report

# 4. 查看 HTML 报告
start docs\loadtest\report\index.html
```

> 压测会产生 30 个用户、28 条报名与对应积分流水；演示前请按 `sql/00`~`04` 重置数据库、`redis-cli flushall`、清空 MQ 队列，并重启服务。
