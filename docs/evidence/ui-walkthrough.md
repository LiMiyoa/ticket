# 小程序 UI 走查证据

- 时间：2026-10-27 20:35–20:44
- 工具：微信开发者工具 2.02 + `miniprogram-automator` 0.13
- 项目：`miniprogram/`（`project.config.json` 使用当前小程序 AppID；换环境时替换）
- 后端：本机运行中的 6 个服务 + 绿色版中间件；学生账号 `student/123456`，检票员 `checker/123456`，主办方 `organizer/123456`

## 走查结果

| # | 页面 | 操作 | 结果 | 截图 |
|---|---|---|---|---|
| 1 | 登录 | 账号登录 / 微信一键登录 | 进入「我的」，角色标签正确；微信登录 `open_id` 已真实落库 | `miniprogram-login.png`、`miniprogram-wechat-login.png` |
| 2 | 活动列表 | 打开首页、查看分类与 4 条活动 | 数据来自网关，余量/倒计时正确 | `miniprogram-index.png` |
| 3 | 活动详情 | 打开 activity 1 | 时间、地点、余量、报名须知完整 | `miniprogram-detail.png` |
| 4 | 我的票夹 | student 登录后切到「我的票」 | 1 条 `PENDING_CHECKIN`，票号正确 | `miniprogram-orders.png` |
| 5 | 电子票 | 点击订单卡片 | 服务端二维码渲染，票号/订单号/取消入口正常 | `miniprogram-ticket.png` |
| 6 | 检票核销 | checker 登录，输入票号确认 | 核销成功，返还 5 分，显示核销时间 | `miniprogram-verify.png` |
| 7 | 已核销票 | student 再看票夹/电子票 | 状态 `CHECKED_IN`，二维码替换为已核销提示 | `miniprogram-orders-checked.png`、`miniprogram-ticket-checked.png` |
| 8 | 重复核销 | checker 再次核销同一票号 | 「核销失败 / 票据已核销」 | `miniprogram-verify-duplicate.png` |
| 9 | 诚信分 | student 打开「诚信分」 | 100 分 / 优秀，流水 +100、-5、+5 | `miniprogram-credit.png` |
| 10 | 主办方发布 | organizer 登录后进入发布页 | 表单字段完整，可进入填写 | `miniprogram-mine-organizer.png`、`miniprogram-publish.png` |
| 11 | 活动审核 | admin 登录 →「活动审核」 | 待审核列表、通过/驳回按钮；审核接口已验证通过 | — |

## 关键结论

- 前端页面与网关 API 联通正常，`BASE_URL=http://127.0.0.1:8080` 在模拟器中可用。
- 登录、报名、票夹、电子票、核销、诚信分形成完整闭环；核销后积分从 95 回到 100。
- 重复核销提示与后端 `4008` 语义一致。
- 「微信一键登录」已走通 `wx.login` → 后端 `/api/user/login/wx` → 微信 `jscode2session`，`sys_user.open_id` 以 `oMPIVx...` 开头；真实凭据通过进程环境变量注入，不写入仓库。
- `project.config.json` 已填当前 AppID；如果换账号或换小程序，替换为自己的有效 AppID 即可。
