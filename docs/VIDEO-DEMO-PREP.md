# 项目演示分镜前置准备清单

> 对应《6 分钟视频录制方案》表 3 / 表 4 的 6 个演示片段。
> **当前已推进到片段 6 的起始状态**：student 4 分，activity2 剩余 50，订单 0；DevTools 停在「活动」列表。
> 片段 6 录制时不要先做其它报名；录完再 `-ResetData` 恢复。

---

## 一、当前已准备好的状态

| 项目 | 当前值 | 状态 |
|---|---|---|
| 6 个服务 | 8080/8081/8082/8083/8084/8090 全部 `UP` | ✅ |
| Nacos | gateway / user / activity / credit / order 共 5 个 | ✅ |
| 微信开发者工具 | 已打开 `miniprogram/`，已编译，AppID 已配置 | ✅ |
| 当前小程序页面 | **student 已登录，停在「活动」列表** | ✅ |
| student | id=4，诚信分 **4**，报名 **0** 条 | ✅ |
| activity 1「2025 校园迎新晚会」 | 剩余 **200/200**，热门，最低诚信分 60 | ✅ |
| activity 2「人工智能前沿讲座」 | 剩余 **50/50**，非热门 | ✅ |
| 管理员活动审核 | 「我的 → 活动审核（管理员）」页面已补，接口已验证 | ✅ |

当前片段 6 截图：`docs/evidence/miniprogram-demo-base.png`

快速自检：

```powershell
cd C:\Users\ASUS\Desktop\项目000\项目
.\scripts\demo-stage.ps1 -Stage Check
```

---

## 二、6 个片段的前置条件与准备动作

### 片段 1：student 报名 activity 1（2:03–2:48）

**前置状态**

- student 已登录，停在「活动」列表；
- 诚信分 100，报名 0；
- activity 1 剩余 200，热门，最低诚信分 60。

**录制操作**

1. 点「2025 校园迎新晚会」；
2. 详情页停留，展示“剩余 200/200、保证金 5 分、热门 ≥60”；
3. 点「立即报名」→「确定」；
4. 停在报名成功/票夹入口，展示积分 95、名额 199。

**当前是否可以录**：✅ 可以直接录，不要再点其他报名。

---

### 片段 2：我的票夹 / 电子票（2:48–3:13）

**前置状态**

- 片段 1 已成功报名，票夹有 1 条 `PENDING_CHECKIN`；
- 票号已生成。

**准备动作**

片段 1 录完后，运行一次，把票号复制到剪贴板：

```powershell
.\scripts\demo-stage.ps1 -Stage Ticket
```

输出会包含 `ticket=CT...`，并自动复制到剪贴板。

**录制操作**

1. 我的 → 我的票 → 待核销；
2. 点订单 → 电子票；
3. 二维码完整露出 2 秒，票号/时间/地点/订单号可见。

> 片段 3 需要输入票号，录制时直接 `Ctrl+V` 粘贴，不要现场背。

---

### 片段 3：checker 核销 + 重复核销（3:13–3:43）

**前置状态**

- 片段 1 的订单仍是 `PENDING_CHECKIN`；
- checker 账号可登录；
- 票号已在剪贴板。

**准备动作**

不需要改数据库。录制时切换账号：

1. 我的 → 切换演示账号；
2. 登录 `checker / 123456`；
3. 我的 → 检票核销；
4. 粘贴票号 → 确认核销；
5. 再点一次「确认核销」，展示“票据已核销”。

**预期**

- 第一次：核销成功，积分 +5（95 → 100），状态 `CHECKED_IN`；
- 第二次：`票据已核销`（code 4008）。

> 票号输入已支持小写/空格自动清理；正常复制粘贴最稳。

---

### 片段 4：organizer 发布 + admin 审核（3:43–4:08）

**前置状态**

- organizer、admin 账号可登录；
- 管理员「活动审核（管理员）」页面已就绪；
- 建议提前想好一个新活动标题，例如“校园摄影展”。

**录制操作**

1. organizer 登录 → 我的 → 主办方中心；
2. 填标题、分类、地点、时间、名额、是否热门、最低诚信分；
3. 保存并提交审核；
4. admin 登录 → 我的 → **活动审核（管理员）**；
5. 看到待审核卡片 → 通过并发布；
6. 回 student 首页刷新，新活动出现。

**如果只想单独录管理员审核片段**

先由 organizer 创建一个待审核活动，停在 admin 审核页；不要提前通过，录完再通过。

**注意**

- 新增了 `pages/audit/audit`，如果 DevTools 提示页面不存在，点一次“编译”或重新打开项目；
- 审核通过后活动会立即出现在首页，剩余名额同步 Redis。

---

### 片段 5：诚信分 + 管理员强制爽约（4:08–4:33）

**前置状态**

- student 已有一个 **activity 2 的待核销订单**；
- admin 可登录；
- 当前 student 诚信分应为 100（片段 3 核销后）。

**准备动作（在片段 3 录完后执行一次）**

```powershell
.\scripts\demo-stage.ps1 -Stage Activity2Order
```

它会用 student 报名 activity 2，输出订单与票号；此时积分 100 → 95。

**录制操作**

1. student 打开「诚信分」，展示流水（报名 activity1 -5、核销 +5、报名 activity2 -5）；
2. admin 登录（或用下面的脚本）；
3. 执行强制爽约：

```powershell
.\scripts\demo-stage.ps1 -Stage NoShow
```

4. 回 student 票夹/诚信分：状态 `NO_SHOW`，积分再 -5（95 → 90）。

**注意**

- 爽约必须在 activity 2 有 `PENDING_CHECKIN` 订单时执行；
- 不要重复执行 `NoShow`，第二次不会重复扣分，但画面会没有变化。

---

### 片段 6：Seata 回滚证据（4:33–5:08）

**前置状态**

- student 诚信分 **4**；
- activity 2 剩余 **50**；
- 订单 0（activity 2 没有成功订单）；
- 日志/数据库窗口已打开。

**准备动作（片段 5 录完后，先重置，再压分）**

```powershell
cd C:\Users\ASUS\Desktop\项目000\项目
.\scripts\start-all.ps1 -ResetData
.\scripts\demo-stage.ps1 -Stage LowCredit
```

`LowCredit` 会把 student 从 100 压到 4（只用于回滚片段），并打印当前积分。

**录制操作**

1. student 登录（重置后如 token 失效，重新登录）；
2. 报名 activity 2；
3. 预期：`积分不足`（code 3001）；
4. 切到日志窗口；
5. 切到数据库窗口，展示订单 0、activity 2 remaining 50。

**日志窗口提前开好**

```powershell
Get-Content .\env\logs\apps\order-service.log -Wait -Tail 50 |
  Select-String '分支|Rollback|Global'
```

录制时只切窗口，不现场敲命令。

**数据库窗口提前开好**

```powershell
mysql -uroot -p123456 -e "SELECT COUNT(*) AS orders FROM campus_order.enrollment_order WHERE activity_id=2; SELECT remaining FROM campus_activity.activity WHERE id=2;"
```

> 只让镜头看到结果，不要把密码、连接串拍进去；命令可在录制前执行，窗口保留结果。

---

## 三、录制窗口清单

| # | 窗口 | 用途 |
|---|---|---|
| 1 | `答辩汇报.pptx` 全屏 | P1/P3/P4/P6/P14/P16 |
| 2 | 微信开发者工具（student 已登录，活动列表） | 片段 1–6 |
| 3 | Nacos 服务列表 `http://127.0.0.1:8848/nacos` | 5 服务在线 |
| 4 | Sentinel `http://127.0.0.1:8858` | 限流规则截图 |
| 5 | RabbitMQ `http://127.0.0.1:15672` | 延迟/死信队列 |
| 6 | order-service 日志窗口 | 报名分支、3001 失败 |
| 7 | Seata TC 日志窗口 | `Rollback` / 全局事务回滚 |
| 8 | MySQL 实时查询窗口 | 订单 0、名额 50（每 3 秒刷新） |

建议浏览器只留 Nacos / Sentinel / RabbitMQ 三个标签，不要露书签和个人页面。

---

## 四、录制顺序与数据依赖

按下面顺序录，避免数据互相影响：

```text
1 报名 activity1
2 票夹/电子票
3 checker 核销
4 organizer 发布 + admin 审核
5 activity2 报名 + admin 爽约
6 重置 → 压到 4 分 → 报名失败 → 日志/数据库
```

- 片段 5 之前执行 `Activity2Order`；
- 片段 6 之前必须 `-ResetData`，否则 activity2 可能是 49、积分不是 100；
- 片段 6 的 `LowCredit` 只用于最后一段，录完再 `-ResetData` 恢复。

---

## 五、录完后的恢复

```powershell
.\scripts\start-all.ps1 -ResetData
```

恢复到：4 个演示账号、4 个活动、0 条报名、student 100 分。

如果只重录片段 6，可以只重置数据后重新压分，不会影响 PPT 录制。

---

## 六、失败备用

| 问题 | 备用 |
|---|---|
| 报名失败 | 检查 8080/8082 是否 UP，`demo-stage -Stage Check` |
| 票号核销失败 | 用 `Ticket` 重新复制票号；确认订单仍为 `PENDING_CHECKIN` |
| 管理员审核页不存在 | DevTools 点“编译”或关闭项目重开；确认 `app.json` 已含 `pages/audit/audit` |
| 爽约无变化 | 确认 activity2 有待核销订单，再执行 `NoShow` |
| 回滚没有证据 | 用联调保存的日志/截图，不要伪造现场结果；重录片段 6 |
| 数据被改乱 | `start-all.ps1 -ResetData`，从片段 1 重录 |

---

## 七、已替你打开的窗口与脚本

- Nacos、Sentinel、RabbitMQ、Spring Boot Admin 已在 Edge 打开；
- order-service.log 实时窗口已打开（分支/3001）；Seata TC 日志窗口已打开（Rollback）；
- MySQL 实时查询窗口已打开，每 3 秒刷新订单数/activity2 剩余名额；
- `答辩汇报.pptx` 已在 WPS 打开；
- 微信开发者工具已停在 student 的「活动」列表；
- 一键打开 Nacos/Sentinel/Rabbit/SBA/日志窗口：`.\scripts\open-demo-windows.ps1`。

> 原录制方案里的路径 `C:\Users\szf\Desktop\项目` 是模板路径；本机实际路径是
> `C:\Users\ASUS\Desktop\项目000\项目`，请以本清单为准。

---

## 八、片段 6 order 日志窗口（已生成）

已用 student（4 分）真实发起一次 activity2 报名，接口返回 code=3001；订单未落库、名额仍为 50。

窗口标题：`SEGMENT 6 - ORDER LOG / SEATA ROLLBACK`

窗口内展示：

- `分支 1/3：报名订单已创建`
- `分支 2/3：名额扣减成功`
- `远程调用失败，action=扣减诚信积分失败, code=3001`
- `业务异常: code=3001`
- 数据库复核：activity2 订单 0、remaining 50

同一个 Windows Terminal 里还有两个标签：

- `SEGMENT 6 - DB LIVE`：每 3 秒刷新订单数/名额；
- Seata TC log：显示 `Rollback`。

录制时切到这个终端窗口即可，不需要现场敲命令。
