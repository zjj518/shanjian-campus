# API速查

同源路径前缀`/api`，JSON采用UTF-8。错误响应至少含`message`；未预期服务异常另含`traceId`。该MVP尚未采用原报告中的完整业务码体系。

## 登录与CSRF

1. `GET /auth/csrf`取得`token`及`headerName`，保留服务端会话Cookie。
2. 每个写请求添加该请求头。`POST /auth/login`使用表单编码字段`username`、`password`。
3. 登录成功后重新调用`GET /auth/csrf`取得新令牌，再发后续写请求。
4. `GET /auth/me`读取当前用户；`POST /auth/logout`退出并失效会话。

没有登录返回401，权限不足或CSRF验证失败返回403。禁止关闭CSRF来解决调试问题。

## 路由

| 方法与路径 | 作用 | 角色 |
| --- | --- | --- |
| GET `/config` | 模式与版本 | 公开 |
| POST `/auth/register` | 学号格式、昵称、密码注册 | 公开，只创建学生 |
| GET `/dishes?q=&canteen=&category=` | 菜品筛选 | 公开 |
| GET `/dishes/{id}` | 详情与最新已发布评价 | 公开 |
| GET `/rankings` | 近30天Top10评分榜 | 公开 |
| POST `/media` | multipart字段`file`上传 | 学生 |
| GET `/media/{key}` | 按发布状态与所有权读取图片 | 公开或授权 |
| POST `/reviews` | 创建待审核评价 | 学生 |
| PATCH `/reviews/{id}` | 作者24小时内修改、回待审 | 学生 |
| DELETE `/reviews/{id}` | 作者24小时内逻辑撤回 | 学生 |
| GET `/me/reviews` | 自己的评价与处理理由 | 登录用户 |
| GET `/merchant/reviews` | 本档口已发布评价 | 商户 |
| POST `/merchant/reviews/{id}/reply` | 公开回复 | 本档口商户 |
| POST `/tickets` | 举报或申诉 | 登录用户；申诉限本档口商户 |
| GET `/me/tickets` | 自己提交的反馈 | 登录用户 |
| GET `/admin/reviews` | 当前范围待审队列 | 管理员/管理方 |
| POST `/admin/reviews/{id}/audit` | 通过/驳回 | 管理员/管理方 |
| GET `/admin/tickets` | 当前范围反馈列表 | 管理员/管理方 |
| POST `/admin/tickets/{id}/resolve` | 隐藏/恢复/不成立 | 管理员/管理方 |
| GET `/admin/dishes` | 当前范围含下架菜品 | 管理员/管理方 |
| POST `/admin/dishes` | 添加菜品 | 系统管理员 |
| PUT `/admin/dishes/{id}` | 编辑或下架 | 管理员/管理方 |
| GET `/stats` | 当前范围近30天统计 | 商户/管理员/管理方 |
| GET `/stats/export` | 当前范围CSV | 商户/管理员/管理方 |
| GET `/admin/logs` | 最近100条操作记录 | 系统管理员 |

## 常用请求体

提交与修改评价：

```json
{"dishId":1,"score":5,"content":"这道菜味道不错，分量和价格都合适。","mealPeriod":"午餐","imageKey":null}
```

创建时必须携带`Idempotency-Key`，长度8～80字符；客户端使用UUID。同键首次返回201，重复返回200及首次结果。`score`只接受整数，正文按去除两端空白后的Unicode码点计数。

审核：

```json
{"verdict":"PUBLISHED","reason":"内容合规，允许公开"}
```

驳回使用`REJECTED`。审核理由2～300字，重复审核返回409。

举报：

```json
{"reviewId":97,"kind":"REPORT","category":"内容违规","detail":"请核实这条评价中的相关内容。"}
```

商户申诉使用`APPEAL`，说明至少20字。处理接口的`verdict`为`HIDE`、`RESTORE`或`DISMISS`；`RESTORE`只适用于申诉中的已隐藏评价。

## 查询范围限制

列表有硬上限：菜品300条、评价/反馈/日志100条。本版不返回假造的游标或分页总量。后续扩展前先补充正式分页协议，避免大数据时静默遗漏。
