# 接口文档

统一约定：

- 网关地址：`http://127.0.0.1:8080`
- 除白名单接口外，均需请求头 `Authorization: Bearer {token}`
- HTTP 状态码：业务异常通常返回 `200`，业务结果在 `code` 中；网关未认证返回 `401`；服务内 `@PreAuthorize` 权限不足返回 `403`
- `code = 0` 表示成功
- `Long` 类型字段序列化为字符串（避免 JS 精度丢失），前端直接透传即可

```json
{
  "code": 0,
  "message": "成功",
  "data": {},
  "timestamp": 1761540000000
}
```

分页响应：

```json
{
  "code": 0,
  "message": "成功",
  "data": { "total": 4, "page": 1, "size": 10, "records": [] }
}
```

---

## 一、用户服务（gateway → user-service:8081）

### 1.1 微信小程序登录

`POST /api/user/login/wx` （白名单）

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| code | string | 是 | `wx.login()` 返回的临时凭证 |
| nickname | string | 否 | 昵称 |
| avatar | string | 否 | 头像 |

```json
{ "code": "081abc..." }
```

响应：

```json
{
  "code": 0,
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9...",
    "expiresIn": 604800,
    "user": {
      "id": "5",
      "nickname": "微信用户1a2b",
      "certStatus": 0,
      "roles": ["VIEWER"]
    }
  }
}
```

### 1.2 账号登录

`POST /api/user/login/account` （白名单）

```json
{ "username": "student", "password": "123456" }
```

返回结构同上。

### 1.3 当前用户

`GET /api/user/me`

```json
{
  "code": 0,
  "data": {
    "id": "4",
    "nickname": "张同学",
    "realName": "张同学",
    "studentNo": "2021000123",
    "certStatus": 2,
    "status": 1,
    "roles": ["VIEWER"]
  }
}
```

### 1.4 提交实名认证

`POST /api/user/certify`

```json
{ "realName": "张三", "studentNo": "2021000123", "phone": "13800000000" }
```

### 1.5 待审核认证列表（ADMIN）

`GET /api/user/certify/list?page=1&size=10`

### 1.6 审核实名认证（ADMIN）

`POST /api/user/certify/{userId}/audit?pass=true&remark=`

### 1.7 授予角色（ADMIN）

`POST /api/user/{userId}/role?roleCode=ORGANIZER`

### 1.8 角色字典

`GET /api/user/roles/dict`

---

## 二、活动服务（gateway → activity-service:8082）

### 2.1 活动列表

`GET /api/activity/list?page=1&size=10&category=文艺&keyword=晚会&hot=true` （白名单）

只返回 `PUBLISHED` 状态，按开始时间升序。

### 2.2 活动详情

`GET /api/activity/detail/{id}` （白名单）

> 该接口配置了 Sentinel **热点参数限流**（按 activityId，50 QPS），超限返回 `code=5001`。

```json
{
  "code": 0,
  "data": {
    "id": "1",
    "title": "2025 校园迎新晚会",
    "category": "文艺",
    "location": "大学生活动中心·礼堂",
    "startTime": "2025-10-30 19:00:00",
    "endTime": "2025-10-30 21:30:00",
    "capacity": 200,
    "remaining": 198,
    "isHot": 1,
    "minCredit": 60,
    "status": 2,
    "statusText": "已发布",
    "full": false
  }
}
```

### 2.3 活动分类

`GET /api/activity/categories` （白名单）

### 2.4 发布活动（ORGANIZER）

`POST /api/activity`

```json
{
  "title": "2025 校园歌手大赛",
  "category": "文艺",
  "location": "大学生活动中心",
  "startTime": "2025-11-20 19:00:00",
  "endTime": "2025-11-20 21:30:00",
  "capacity": 100,
  "hot": true,
  "minCredit": 60,
  "description": "海选报名，决赛现场评选"
}
```

响应 `data` 为活动 id。创建后状态为「草稿」。

### 2.5 编辑活动（ORGANIZER）

`PUT /api/activity/{id}` （仅草稿 / 已驳回可编辑）

### 2.6 提交审核（ORGANIZER）

`POST /api/activity/{id}/submit` → 状态变为「待审核」

### 2.7 活动审核（ADMIN）

`POST /api/activity/{id}/audit?pass=true&remark=`

审核通过时会把剩余名额同步到 Redis，作为报名预扣的初始值。

### 2.8 待审核活动列表（ADMIN）

`GET /api/activity/audit/list?page=1&size=10`

### 2.9 我发布的活动（ORGANIZER）

`GET /api/activity/mine?page=1&size=10`

### 2.10 下架活动（ORGANIZER / ADMIN）

`POST /api/activity/{id}/offline`

### 2.11 内部接口（不经过网关）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/inner/activity/{id}` | 活动信息（order 校验用） |
| PUT | `/inner/activity/{id}/stock/deduct` | **Seata 分支**：数据库名额 -1 |
| PUT | `/inner/activity/{id}/stock/restore` | **Seata 分支**：数据库名额 +1 |
| PUT | `/inner/activity/{id}/stock/pre-deduct` | 全局事务前 Redis 预扣，返回剩余（-1 未初始化 / 0 不足） |
| PUT | `/inner/activity/{id}/stock/pre-restore` | Redis 名额回补 |

---

## 三、报名服务（gateway → order-service:8084）

### 3.1 报名

`POST /api/order/enroll`

```json
{ "activityId": 1 }
```

响应：

```json
{
  "code": 0,
  "message": "报名成功，已扣除 5 分诚信保证金",
  "data": {
    "id": "1",
    "orderNo": "EO202510271930001234",
    "activityTitle": "2025 校园迎新晚会",
    "status": "PENDING_CHECKIN",
    "statusText": "待核销",
    "ticketCode": "CTABCDEFGH2JK3LM",
    "creditCost": 5,
    "cancelable": true
  }
}
```

可能的业务错误：

| code | 含义 |
|---|---|
| 2002 | 活动未发布 / 已下架 |
| 2003 | 活动已结束 |
| 2006 | 名额已满 |
| 3001 | 诚信积分不足（热门活动门槛或保证金不足） |
| 4002 | 请勿重复报名 |
| 4006 | 该活动已爽约，无法再次报名 |
| 5001 | 报名通道繁忙（Sentinel 限流/熔断） |
| 5002 | 积分服务/活动服务不可用（降级触发，全局事务回滚） |

### 3.2 取消报名

`POST /api/order/{id}/cancel`

限活动开始前 2 小时；返回更新后的订单。超时返回 `code=4004`。

### 3.3 我的票夹

`GET /api/order/my?page=1&size=10&status=PENDING_CHECKIN`

`status` 可选：`PENDING_CHECKIN` / `CHECKED_IN` / `CANCELLED` / `NO_SHOW`

### 3.4 订单详情

`GET /api/order/{id}`

### 3.5 电子票二维码

`GET /api/order/{id}/ticket/qrcode`

```json
{
  "code": 0,
  "data": {
    "ticketCode": "CTABCDEFGH2JK3LM",
    "qrBase64": "data:image/png;base64,iVBORw0KGgo..."
  }
}
```

### 3.6 扫码核销（CHECKER）

`POST /api/order/verify`

```json
{ "ticketCode": "CTABCDEFGH2JK3LM" }
```

```json
{
  "code": 0,
  "data": {
    "orderId": "1",
    "activityTitle": "2025 校园迎新晚会",
    "activityLocation": "大学生活动中心·礼堂",
    "ticketCode": "CTABCDEFGH2JK3LM",
    "checkedAt": "2025-10-30 18:52:11",
    "statusText": "已核销",
    "message": "核销成功，诚信保证金 5 分已返还"
  }
}
```

错误：`4007` 票据无效、`4008` 已核销、`2003` 活动已结束。

### 3.7 活动报名名单（ORGANIZER）

`GET /api/order/activity/{activityId}?page=1&size=20&status=`

### 3.8 签到统计（ORGANIZER）

`GET /api/order/activity/{activityId}/stats`

```json
{
  "code": 0,
  "data": {
    "activityId": "1",
    "total": 12,
    "pending": 3,
    "checkedIn": 7,
    "cancelled": 1,
    "noShow": 1,
    "checkinRate": 58.3
  }
}
```

### 3.9 手动触发爽约判定（ADMIN，演示用）

`POST /api/order/noshow/judge?activityId=1`

可选参数 `force=true`：跳过「活动已结束」校验，用于演示或运营补判；不带时只处理已结束活动。
无论是否 force，都只更新 `PENDING_CHECKIN` 状态的订单，重复调用不会重复扣分。

---

## 四、积分服务（gateway → credit-service:8083）

### 4.1 我的诚信分

`GET /api/credit/my`

```json
{
  "code": 0,
  "data": {
    "userId": "4",
    "score": 95,
    "level": "GOOD",
    "levelText": "良好",
    "hotActivityThreshold": 60
  }
}
```

### 4.2 积分流水

`GET /api/credit/logs?page=1&size=20`

```json
{
  "code": 0,
  "data": {
    "total": 3,
    "records": [
      {
        "id": "3",
        "userId": "4",
        "changeAmount": -5,
        "balance": 95,
        "bizType": "ENROLL",
        "refOrderId": "1",
        "remark": "报名《2025 校园迎新晚会》",
        "createTime": "2025-10-27 19:30:00"
      }
    ]
  }
}
```

`bizType`：`INIT` / `ENROLL` / `CANCEL_REFUND` / `CHECKIN_REFUND` / `NO_SHOW_PENALTY`

### 4.3 积分规则

`GET /api/credit/rules`

### 4.4 内部接口（不经过网关）

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/inner/credit/deduct` | **Seata 分支**：扣分（余额不足返回 3001 触发回滚） |
| POST | `/inner/credit/refund` | **Seata 分支**：返还（封顶 200） |
| POST | `/inner/credit/penalty` | 爽约扣罚（最低扣到 0） |
| GET | `/inner/credit/account/{userId}` | 查询分值 |

请求体：

```json
{
  "userId": 4,
  "amount": 5,
  "bizType": "ENROLL",
  "refOrderId": 1,
  "remark": "报名《2025 校园迎新晚会》"
}
```

---

## 五、错误码

| code | 含义 |
|---|---|
| 0 | 成功 |
| 400 | 参数校验失败 |
| 401 | 未登录 / token 过期 |
| 403 | 无权限 |
| 1001~1008 | 用户相关（不存在 / 密码错误 / 未实名 …） |
| 2001~2007 | 活动相关（不存在 / 未发布 / 已结束 / 名额满 …） |
| 3001~3002 | 积分相关（不足 / 账户不存在） |
| 4001~4009 | 报名与票据（重复报名 / 状态不允许 / 票据无效 …） |
| 5001 | 服务繁忙（限流 / 熔断） |
| 5002 | 远程服务调用失败 |
| 9999 | 系统异常 |

完整枚举见 `common/src/main/java/com/campus/ticket/common/api/ResultCode.java`。
