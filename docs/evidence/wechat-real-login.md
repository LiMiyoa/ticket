# 真实微信登录验证证据

- 时间：2026-10-27 22:21
- 环境：微信开发者工具 2.02 + 本机 `user-service`（`WX_MOCK=false`，真实 AppID/Secret 由进程环境变量注入）
- 小程序项目：`miniprogram/`（`project.config.json` 已填真实 AppID）
- 后端网关：`http://127.0.0.1:8080`

## 链路

```text
小程序 wx.login
  -> POST /api/user/login/wx {"code":"..."}
  -> user-service WxApiClient
  -> GET https://api.weixin.qq.com/sns/jscode2session
  -> openid
  -> sys_user.open_id 落库
  -> 返回 JWT，进入「我的」
```

## 结果

| 项 | 结果 |
|---|---|
| `wx.login` 取 code | 成功 |
| 微信 `jscode2session` | 成功返回 `openid` / `session_key` |
| 后端登录接口 | `code=0`，返回 JWT |
| 用户落库 | `sys_user.id=5`，`open_id=oMPIVx...3Klg`（非 `mock_` 前缀） |
| UI | 自动进入「我的」，昵称「微信用户3Klg」，角色 `VIEWER` |

截图：[miniprogram-wechat-login.png](miniprogram-wechat-login.png)

## 验证中发现的缺陷（D-10）

第一次真实登录失败，前端停在登录页，后端返回 401。日志：

```text
WxApiClient - 调用微信接口异常: UnknownContentTypeException
```

根因：微信 `jscode2session` 返回 `Content-Type: text/plain`，原代码用 `RestTemplate.getForObject(..., Map.class)`，Jackson 转换器因内容类型不匹配抛 `UnknownContentTypeException`。

修复：改为 `String.class` 接收原始响应，再用 `ObjectMapper.readValue(raw, Map.class)` 解析；异常日志只打印异常类名，不打印带 `secret` 的请求 URL。

## 安全说明

- `AppSecret` 不写入 `application.yml`、不写入 Git、不写入本文档；只通过 `WX_APPID` / `WX_SECRET` 环境变量注入到 `user-service` 进程。
- 截图和日志中不包含 `secret` 或完整 `openid`。
- 本机重启后需要重新设置环境变量，或改用操作系统的密钥管理/启动脚本注入。

> 说明：本验证产生的微信用户与登录态已在演示前重置；当前数据库只保留 4 个演示账号。
