# 校园失物招领与暂存认领系统——API 接口设计（草稿）

| 项目 | 内容 |
|---|---|
| 文档版本 | v0.1（设计草图，待评审） |
| 日期 | 2026-12-15 |
| 负责人 | 孟圣雨（API 接口设计） |
| 依据 | SRS v3.0（`docs/srs-v3.0.md`）、分析规约与矩阵 v1（PR #63）、[设计输入](design-input-v0.1.md)、[技术选型](technical-options.md)、`models/sequence-diagrams.md`（D01～D13）、`docs/use-cases.md` |
| 技术栈 | Vue 3 + TypeScript / Java 21 + Spring Boot / PostgreSQL / Spring Security（同源会话 + CSRF）/ OpenAPI 3 |
| 状态 | 需求侧仅作草图；接口路径、字段和错误码以本文为准，评审后进入 `docs/api/openapi.yaml` |

> **先走通的路径**（与设计输入一致）：关闭在线认领与通知 → 工作人员接收一件无招领帖的物品 → 失主现场核验领取；三份草图都要说明**如何拒绝第二次交付**。

---

## 1 通用约定

### 1.1 基础约定

| 项目 | 约定 |
|---|---|
| 基础路径 | `/api/v1` |
| 数据格式 | JSON（UTF-8）；文件上传用 `multipart/form-data` |
| 时间格式 | ISO 8601 带时区偏移，如 `2026-12-15T10:30:00+08:00`；服务端以 UTC 存储 |
| 分页 | 请求 `page`（默认 1）、`pageSize`（默认 20，最大 100）；响应 `data = { items, page, pageSize, total }` |
| 排序 | 公开检索默认按最后更新时间倒序；可由 `sort=updatedAt,desc` 指定 |
| 统一响应 | `{ "code": "OK", "message": "成功", "data": {…}, "traceId": "…" }`；错误响应 `data` 为 `null` 或字段级 `errors` |
| 空结果 | 无匹配返回 `200 + items: []`，不得返回 404 或空 500 |
| 超时/重试 | 外部依赖超时 10 s；写操作幂等见 §1.4 |

### 1.2 认证、会话与权限

- 认证：同源 **Cookie 会话**（Spring Security），演示期可用白名单账号；`IF-01` 校园身份接入前不得假定统一认证可用（TBC-01）。
- CSRF：所有非 GET 请求须带 `X-CSRF-TOKEN`，缺失返回 `403 CSRF_INVALID`。
- 角色：`R1 访客`（未登录）、`R2 普通用户（师生）`、`R3 暂存点工作人员`、`R4 系统管理员`。失主/拾得者/认领申请人都是 `R2` 的业务身份，不单独建账号。
- 鉴权在**服务端**执行，前端隐藏按钮不算控制。权限判定组合：角色 + 本人（`ownerId`）+ 本点（`storageLocationId`）+ 对象状态 + 字段白名单。
- 角色变更在**下一次请求**生效（无缓存延迟）。
- 无权限返回 `403`，响应体**不包含**目标对象任何字段；未登录返回 `401`（前端跳转登录页）。

| 能力 | R1 | R2 | R3 | R4 |
|---|---|---|---|---|
| 浏览/检索公开信息、查看归属证明指引 | ✅ | ✅ | ✅ | ✅ |
| 发布寻物/招领、本人维护、提供线索 | – | ✅ | ✅（按 2.5 矩阵） | – |
| 提交/补证认领申请、查看本人申请 | – | ✅ | – | – |
| 暂存登记、接收确认、库存查询、经手记录、审核与交付 | – | – | ✅（本点） | 只读 |
| 争议发起 / 裁定；处置审批；下架信息；角色管理 | – | – | 发起 | ✅ |
| 审计日志、举报队列、跨点查询 | – | – | – | ✅（本点工作人员仅相关） |

### 1.3 统一错误模型

**HTTP 状态码 + 业务 `code` 双层表达**：HTTP 表达可分类的语义，`code` 表达具体原因。

| HTTP | code（示例） | 含义 / 典型场景 |
|---|---|---|
| 400 | `BAD_REQUEST` | 参数格式错误、JSON 解析失败 |
| 401 | `AUTH_REQUIRED` / `AUTH_INVALID` | 未登录 / 凭据错误 |
| 403 | `FORBIDDEN`、`SELF_REVIEW_FORBIDDEN`、`NOT_OWNER`、`OUT_OF_SCOPE` | 越权、自审、非本人、跨暂存点 |
| 404 | `NOT_FOUND` | 对象不存在（不区分「无权限」时统一 404 亦可，见下） |
| 409 | `IDEMPOTENCY_CONFLICT`、`ALREADY_CLAIMED`、`HANDOVER_CONFLICT`、`DUPLICATE_IN_PROGRESS`、`ALREADY_DISPOSED`、`BLOCKED_BY_DISPUTE`、`BLOCKED_BY_APPLICATION`、`VERSION_CONFLICT`、`LAST_ADMIN` | 重复/并发冲突、状态不允许 |
| 422 | `VALIDATION_FAILED`、`SENSITIVE_CONTENT`、`RULE_DISABLED`、`RULE_NOT_CONFIGURED`、`INVALID_TRANSITION` | 字段校验失败、敏感内容未遮蔽、功能未启用、规则未配置 |
| 429 | `RATE_LIMITED` | 限流（发布 10 条/24h、线索 5 条/24h、举报 3 次/24h 等拟议阈值） |
| 500 | `INTERNAL_ERROR` | 未预期异常（不返回堆栈） |
| 503 | `AUDIT_FAILED`、`DEPENDENCY_UNAVAILABLE` | 审计写入失败（拒绝返回材料）、外部依赖失败 |

**规则：**

1. `422 VALIDATION_FAILED` 的 `errors` 必须是 `[{ "field": "lostLocation", "code": "REQUIRED", "message": "遗失地点必填" }]`，前端可逐字段定位。
2. 错误响应**不得**包含私有字段、他人隐私、堆栈或数据库信息；`message` 面向用户。
3. 对同一对象的「不存在」与「无权查看」，可在 `404`/`403` 间取一致策略；建议**对他人资源统一 404**，避免探测（材料访问越权除外，按 403 记录审计）。
4. 审计相关失败用 `503 AUDIT_FAILED`，且**不返回材料内容或链接**（先审计后返回，D06/D10）。

### 1.4 幂等、并发与事务

| 写操作 | 幂等键 | 重复请求结果 |
|---|---|---|
| `POST /custody-records`（登记） | 必填 `Idempotency-Key`（请求级 UUID） | 同一键返回**同一** `recordId` 与 `registrationNo`，不新增记录；编号冲突由服务端重试（≤3 次拟议），耗尽返回 `409 NUMBER_RETRY_EXHAUSTED`，且不写成功回执/经手 |
| `POST /custody-records/{id}/handover`（交付） | 必填 | 同一键返回原交付结果；不同键再次交付返回 `409 ALREADY_CLAIMED`（保留原交付记录） |
| `POST /claims/{id}/review`（审核） | 必填 | 同一决定重复提交幂等；不同决定返回 `409 REVIEW_DECIDED` |
| `POST /disputes/{id}/resolve`、`POST /dispositions/{id}/approve` | 必填 | 同上，重复提交返回原结果；状态不允许返回 `409` |

- 同一登记上的交付、发起争议、发起处置**串行复查**：数据库行锁或版本条件（`version` / `WHERE status = ...`）+ 唯一约束。
- 任一必要写入失败（交付记录、经手、审计）则**整体回滚**，冲突方不得留下成功经手事实。
- 并发交付只有一次成功；失败方 `409 HANDOVER_CONFLICT`，`data = { "existingHandoverAt": "…", "handedOverBy": "…" }`（不含私密信息）。

### 1.5 字段与隐私

- **公开字段白名单**：`GET /public/**` 只返回 `id、类别、时间、地点、公开描述、状态、更新时间、核实点位、领取指引`；**永不返回**联系方式、独有特征（`privateFeatures`）、库位、证明材料、审核内部备注。
- `privateFeatures`、联系方式只对 `R3/R4` 按需返回，或经授权材料接口返回。
- 审计日志、证明材料访问、角色变更等敏感响应不缓存（`Cache-Control: no-store`）。
- 错误与日志脱敏：手机号中间四位、证件号、口令不落日志。

### 1.6 文件与材料

| 端点 | 说明 | 权限 |
|---|---|---|
| `POST /files` | `multipart/form-data`：`file`、`purpose`（`PUBLIC_IMAGE` / `EVIDENCE`）。返回 `{ fileId, purpose, ref }`；`EVIDENCE` 私有桶 | R2/R3/R4 |
| `GET /files/{fileId}/url` | 返回短时签名 URL（≤5 分钟）；`EVIDENCE` 需先写审计（见 §3.6） | 按用途：公开图 R1；证据 R3/R4 且审计成功 |
| `DELETE /files/{fileId}` | 仅未关联的本人文件可删 | 本人 |

限制：图片 JPEG/PNG ≤10 MB；材料 PDF/JPEG/PNG ≤10 MB；不信任原始文件名。

### 1.7 功能开关（与 TBC 对应）

| 开关（配置项） | 默认 | 未启用时返回 | 对应 |
|---|---|---|---|
| `features.claims.enabled` | 关（TBC-06） | `422 RULE_DISABLED` | 在线认领 UC-18～20 |
| `features.notifications.inApp` | 关（TBC-04） | 不生成通知，接口返回空集 | UC-13 |
| `features.notifications.external` | 关（TBC-04） | `422 RULE_DISABLED` | UC-25 |
| `features.disposition.enabled` | 关（TBC-03） | 处置入口 `422 RULE_NOT_CONFIGURED` | UC-15 |
| `features.reports.enabled` | 待审（TBC-11） | `422 RULE_DISABLED` | UC-22 举报入口 |

> 开关关闭时，已存在的争议仍阻断交付——**争议锁定不因模块关闭而放行**（设计输入 §2）。

---

## 2 端点总表

| # | 方法 | 路径 | 权限 | 对应 UC / FR |
|---|---|---|---|---|
| 1 | POST | `/auth/login` | R1 | UC-23 / FR-23 |
| 2 | POST | `/auth/logout` | R2–R4 | UC-23 |
| 3 | GET | `/auth/me` | R2–R4 | UC-23 |
| 4 | GET | `/public/items` | R1 | UC-02 / FR-02 |
| 5 | GET | `/public/items/{id}` | R1 | UC-03 / FR-03 |
| 6 | GET | `/public/storage-locations` | R1 | UC-05 / FR-05 |
| 7 | GET | `/public/evidence-guidance` | R1 | UC-09 / FR-09 |
| 8 | POST | `/lost-posts` | R2 | UC-01 / FR-01 |
| 9 | PATCH | `/lost-posts/{id}` | R2（本人） | UC-16 / FR-16 |
| 10 | POST | `/lost-posts/{id}/tips` | R2/R3 | UC-17 / FR-17 |
| 11 | GET | `/lost-posts/{id}/tips` | 本人 / R3 / R4 | UC-17 |
| 12 | POST | `/found-posts` | R2 | UC-04 / FR-04 |
| 13 | GET | `/found-posts/{id}/receipt` | R2（本人） | UC-06 / FR-06 |
| 14 | POST | `/custody-records` | R3 | UC-07 / FR-07 |
| 15 | GET | `/custody-records` | R3（本点）/ R4 | UC-08 / FR-08 |
| 16 | GET | `/custody-records/{id}` | R3（本点）/ R4 | UC-08 |
| 17 | GET | `/custody-records/{id}/events` | R3（本点）/ R4 | UC-21 / FR-21 |
| 18 | POST | `/custody-records/{id}/disputes` | R3 | UC-14 / FR-14 |
| 19 | GET | `/disputes` | R3 / R4 | UC-14 |
| 20 | POST | `/disputes/{id}/resolve` | R4 | UC-14 |
| 21 | POST | `/custody-records/{id}/handover` | R3 | UC-11 / FR-11 |
| 22 | POST | `/custody-records/{id}/claims` | R2 | UC-18 / FR-18 |
| 23 | GET | `/claims/{id}` | 本人 / R3 / R4 | UC-20 / FR-20 |
| 24 | GET | `/claims`（`mine=true`） | R2 | UC-20 |
| 25 | POST | `/claims/{id}/evidences` | R2（本人） | UC-19 / FR-19 |
| 26 | POST | `/claims/{id}/review` | R3 | UC-10 / FR-10 |
| 27 | GET | `/claims/{id}/evidences` | R3 / R4 | UC-10、UC-12 / FR-10、FR-12 |
| 28 | POST | `/custody-records/{id}/dispositions` | R3 | UC-15 / FR-15 |
| 29 | POST | `/dispositions/{id}/approve` | R4 | UC-15 |
| 30 | GET | `/notifications` | R2（本人） | UC-13 / FR-13 |
| 31 | POST | `/notifications/{id}/read` | R2（本人） | UC-13 |
| 32 | PUT | `/me/notification-preferences` | R2 | UC-25 / FR-25 |
| 33 | POST | `/reports` | R2/R3 | UC-22 / FR-22 |
| 34 | GET | `/reports` | R4 | UC-22 |
| 35 | POST | `/reports/{id}/resolve` | R4 | UC-22 |
| 36 | POST | `/admin/contents/{type}/{id}/restore` | R4 | UC-22 |
| 37 | GET | `/admin/users` | R4 | UC-23 / FR-23 |
| 38 | PUT | `/admin/users/{id}/roles` | R4 | UC-23 |
| 39 | GET | `/admin/audit-logs` | R4 | NFR-SEC-04 |
| 40 | GET | `/admin/storage-locations` | R4 | UC-05 / FR-05 |
| 41 | POST | `/admin/storage-locations` | R4 | UC-05 |
| 42 | PUT | `/admin/storage-locations/{id}` | R4 | UC-05 |
| 43 | POST | `/admin/storage-locations/{id}/verify` | R4 | UC-05 |

> 未列出的「违规信息恢复」走 #36；「直接下架」由 #35 对举报单处理，管理员巡查发现的问题可先建内部核查记录（同 #33 的服务端来源，`reporter=null`）。

---

## 3 端点详述

### 3.1 认证与账户

#### POST /auth/login

| 项 | 内容 |
|---|---|
| 权限 | 匿名 |
| 请求体 | `{ "identity": "学号/工号", "credential": "口令" }` |
| 成功 | `200`，`Set-Cookie: JSESSIONID`；`data = { userId, name, roles: ["R2"], mustChangePassword: false }` |
| 失败 | `401 AUTH_INVALID`（不区分账号不存在/口令错误）；连续 5 次失败后 `429` 并锁定 15 分钟（BR-23-5，拟议） |
| 说明 | 校园认证不可用时降级为白名单登录，响应中 `data.authMode = "WHITELIST_FALLBACK"`（FR-23 A1） |

#### GET /auth/me

返回 `{ userId, name, roles, authMode }`；未登录 `401`。角色变更在下一次请求生效。

#### PUT /admin/users/{id}/roles（#38）

请求体 `{ "roles": ["R3"], "reason": "…" }`；仅 R4。成功 `200 { userId, roles }`；目标为最后一个管理员且将撤销其 R4 → `409 LAST_ADMIN`；记录审计（角色变更）。

### 3.2 公开查询

#### GET /public/items（#4）

查询参数：

| 参数 | 类型 | 说明 |
|---|---|---|
| `type` | `lost` / `found` | 可选；默认两者 |
| `category` | string | 物品类别（枚举：生活用品/证件/电子产品/随身/学习/其他） |
| `from` / `to` | ISO 时间 | 时间范围（遗失/发现时间） |
| `location` | string | 地点关键词 |
| `keyword` | string | 关键词（≤50 字符） |
| `page` / `pageSize` | int | 分页 |

响应 `200`：`data = { items: [ { id, type, category, time, location, summary, status, updatedAt } ], page, pageSize, total }`。**不返回** `privateFeatures`、联系方式、库位、证据。

错误：`422 VALIDATION_FAILED`（时间倒置、类别非法）；无匹配 `200 + []`。

#### GET /public/items/{id}（#5）

响应 `200`：

```json
{
  "id": "LP-…或FP-…",
  "type": "found",
  "category": "电子产品",
  "time": "2026-12-14T09:00:00+08:00",
  "location": "图书馆二楼",
  "summary": "…公开描述…",
  "status": "寻找中|已找回|已关闭|已下架|已发布|待核实",
  "updatedAt": "2026-12-15T09:30:00+08:00",
  "custody": {
    "state": "NOT_RECEIVED | PENDING_VERIFY | IN_STORAGE | DISPUTED | CLAIMED | DISPOSED",
    "stateUpdatedAt": "…",
    "storagePoint": null,
    "pickupLocation": null,
    "serviceHours": null,
    "pickupHint": null
  }
}
```

- `custody.state = IN_STORAGE` 才返回 `storagePoint / pickupLocation / serviceHours / pickupHint`；`DISPUTED` 返回「暂停交付」，不返回领取指引；`CLAIMED/DISPOSED` 不再返回领取指引。
- 未关联登记时 `state = NOT_RECEIVED`，**不得**出现虚构地点或时段（AC-03-2）。
- `custody` 状态为派生展示，不新增 `CustodyRecord` 状态枚举。

#### GET /public/storage-locations（#6）

返回 `{ items: [ { id, name, address, serviceHours, verified: true|false, acceptsStorage: true|false } ] }`；未核实点位 `verified=false`，前端须显示「待核实」；`acceptsStorage=false` 的岗位不出现在可移交清单。

#### GET /public/evidence-guidance（#7）

返回 `{ types: ["未公开特征描述","外观描述","物品照片","购买记录","序列号/独特标记","使用痕迹或聊天记录"], privacyNotes: [ … ] }`。**不收集**身份证号、完整学号、设备口令。

### 3.3 寻物信息

#### POST /lost-posts（#8）

请求体（必填 `category, lostAt, lostLocation, description`，选填 `images[]`, `contactVisibility`）：

```json
{
  "category": "证件",
  "lostAt": "2026-12-14T08:00:00+08:00",
  "lostLocation": "图书馆",
  "description": "校园卡遗失，卡面有划痕",
  "contactVisibility": "NONE",
  "images": []
}
```

成功：`201 { id, status: "寻找中", publicPreview: {…} }`。
错误：`422 VALIDATION_FAILED`（逐字段）；`422 SENSITIVE_CONTENT`（描述含证件号/完整学号，须先遮蔽，`errors[].field = "description"`）；`429 RATE_LIMITED`（24h > 10 条）；`401`。

#### PATCH /lost-posts/{id}（#9，本人）

请求体：`{ "description"?, "status"?, "version"? }`；`status ∈ 寻找中/已找回/已关闭`。
成功 `200 { id, status, updatedAt, version }`；非本人 `403 NOT_OWNER`；已下架 `409 ALREADY_TAKEN_DOWN`；非法状态转移 `422 INVALID_TRANSITION`；重开「已关闭→寻找中」需 `confirm=true` 并留痕（TBC-08）。
并发生：`409 VERSION_CONFLICT`（可带最新 `version`）。

#### POST /lost-posts/{id}/tips（#10）

请求体：`{ "seenAt", "seenLocation", "description", "images"? }`。
成功 `201 { tipId, status: "NEW" }`；信息非「寻找中」→ `409 NOT_ACCEPTING_TIPS`；描述含联系方式/证件号 → `422 SENSITIVE_CONTENT`（服务端同样校验，不仅前端）；`429 RATE_LIMITED`（24h > 5 条）。

#### GET /lost-posts/{id}/tips（#11）

仅发布者、R3、R4 可读；返回 `[{ tipId, seenAt, seenLocation, description, images, createdAt }]`；对非授权用户 `404`（不暴露线索数量）。

### 3.4 招领与回执

#### POST /found-posts（#12）

请求体：`{ category, foundAt, foundLocation, publicDescription, privateFeatures?, images? }`。
成功 `201 { id, status: "已发布", publicPreview }`；`422 SENSITIVE_CONTENT`（公开描述含敏感串）；`429`。
**发布不创建** `CustodyRecord`（FR-04 ↔ FR-07 各自推进）。

#### GET /found-posts/{id}/receipt（#13，本人）

返回：

```json
{ "foundPostId": "FP-…", "receipt": { "state": "NOT_RECEIVED | PENDING_VERIFY | RECEIVED", "storagePoint": null, "receivedAt": null, "storageLocationId": null } }
```

非本人 `403 NOT_OWNER`；通知失败不影响该查询（FR-06）。

### 3.5 暂存与经手

#### POST /custody-records（#14）

请求头：`Idempotency-Key: <uuid>`（必填）；权限 R3，仅本点。

请求体：

```json
{
  "foundPostId": null,
  "category": "电子产品",
  "receivedAt": "2026-12-15T10:00:00+08:00",
  "storageLocationId": "SL-01",
  "storagePlace": "二号柜",
  "registrarNote": "现场登记",
  "privateFeatures": "…",
  "foundAt": null,
  "foundLocation": null
}
```

- 必填：`category`、`receivedAt`、`storageLocationId`（最终必填集见 TBC-07）；
- `foundPostId` 可为 `null`（现场登记，无招领帖）；
- 服务端生成 `registrationNo`（`LF-YYYYMMDD-NNNN`），唯一、不可改、不可复用。

成功：`201 { recordId, registrationNo, status: "IN_STORAGE", receivedAt, storageLocationId }`；同时写 `CustodyEvent(接收)` 与 `AuditLog`。
错误：`409 NUMBER_RETRY_EXHAUSTED`（重试 ≤3 次仍冲突；不落库、不发成功回执）；`422 VALIDATION_FAILED`；`403 OUT_OF_SCOPE`（非本点）；`401`；`503 DEPENDENCY_UNAVAILABLE`（审计写入失败，整体回滚）。

#### GET /custody-records（#15，R3 本点 / R4）

参数：`registrationNo`（精确）、`category`、`status`、`page/pageSize`；默认排除终态（`CLAIMED/DISPOSED`），可用 `includeTerminal=true` 查看；R3 只能看本点；跨点 `403 OUT_OF_SCOPE`。

#### GET /custody-records/{id}（#16）与 GET /custody-records/{id}/events（#17）

- 详情返回 `{ recordId, registrationNo, category, status, receivedAt, storageLocation, storagePlace(仅内部), eventsCount, claimsSummary }`。
- 事件时间线返回 `[{ eventId, type, handledBy, occurredAt, result }]`（只追加，按时间正序）。
- 越权/普通用户 `403`；跨点 `403 OUT_OF_SCOPE`。

### 3.6 争议与处置

#### POST /custody-records/{id}/disputes（#18，R3）

请求体：`{ "reason": "多人认领", "claimIds": ["CA-…"], "description"? }`。
成功 `201 { disputeId, status: "OPEN" }`，同时 `CustodyRecord` 置「争议待复核」，锁定交付。
错误：`409 ALREADY_DISPUTED`、`403 OUT_OF_SCOPE`、`422 VALIDATION_FAILED`（缺原因）、`404`。

#### POST /disputes/{id}/resolve（#20，R4）

请求体：`{ "resolution": "MAINTAIN | REJECT_ALL | APPROVE_ONE", "claimId"?, "conclusion" }`。
- `MAINTAIN`：争议仍「待复核」，不改变申请，继续冻结；
- `REJECT_ALL`：相关申请置「不通过」，物品回「已入库（可重新受理）」；
- `APPROVE_ONE`：指定申请置「通过」，物品回「已入库（可交付）」；
成功 `200 { disputeId, status: "RESOLVED", resolution, ... }`，写 `CustodyEvent(争议裁定)` 与 `AuditLog`，通知相关申请人（若启用）。
错误：`403 SELF_REVIEW_FORBIDDEN`（裁定人涉及本人申请）、`409 ALREADY_RESOLVED`、`422 VALIDATION_FAILED`、`422 RULE_DISABLED`（通知未启用时不下发通知但不影响裁定）。

#### POST /custody-records/{id}/dispositions（#28，R3）

请求体 `{ "method": "DISCARD | DONATE | TRANSFER | OTHER" }`；需 `features.disposition.enabled=true` 且保管期限规则已配置。
成功 `201 { dispositionId, status: "PENDING_APPROVAL" }`；错误：`422 RULE_NOT_CONFIGURED`（未配置期限规则）、`409 BLOCKED_BY_DISPUTE`、`409 BLOCKED_BY_APPLICATION`、`409 ALREADY_DISPOSED`、`403 OUT_OF_SCOPE`。

#### POST /dispositions/{id}/approve（#29，R4）

请求体 `{ "decision": "APPROVE | REJECT", "reason" }`。
- 成功 `200 { dispositionId, status: "DISPOSED | REJECTED", approver, processedAt }`，物品置「已处置」（APPROVE 时）并写经手+审计；
- `403 SELF_APPROVAL_FORBIDDEN`（审批人 = 发起人）；`409 ALREADY_PROCESSED`；`422 RULE_NOT_CONFIGURED`；`403`。

### 3.7 认领申请与审核

#### POST /custody-records/{id}/claims（#22，R2）

需 `features.claims.enabled=true`；请求体 `{ "ownershipDescription", "evidences": [ { "type", "description", "fileId" } ] }`。
成功 `201 { claimId, status: "PENDING", applicationNo }`。
错误：`422 RULE_DISABLED`（在线认领未启用 → 提示现场办理）；`409 DUPLICATE_IN_PROGRESS`（同用户同物品进行中申请）；`409 NOT_CLAIMABLE`（已交付/争议/已处置）；`422 VALIDATION_FAILED`。

#### GET /claims/{id}（#23）与 GET /claims?mine=true（#24）

- 本人读：返回 `{ claimId, applicationNo, status, submittedAt, evidences, timeline, nextStep }`；他人 `404`（统一不区分存在性）。
- 申请状态：`PENDING / NEED_MORE / APPROVED / REJECTED / EXPIRED`；`已领取` 由交付事实派生展示，不新增申请状态。

#### POST /claims/{id}/evidences（#25，R2 本人）

请求体 `{ "description"?, "files": [ { "fileId", "type" } ] }`；仅 `NEED_MORE` 可提交；成功 `200 { claimId, status: "PENDING", evidenceCount }`；状态不对 `409 INVALID_TRANSITION`；超 3 次或超期 `409`（按已批准配置，未批准不自动失效）；他人 `404`。

#### POST /claims/{id}/review（#26，R3）

请求体 `{ "decision": "APPROVE | REJECT | NEED_MORE", "reason": "…" }`。

- 自审：审核人 = 申请人 → `403 SELF_REVIEW_FORBIDDEN`（BR-10-4）；
- 三种决定**都**创建 `ClaimReview`（决定、理由、审核人、时间），并更新 `ClaimApplication.status`；
- `APPROVE` → `APPROVED`；`REJECT` → `REJECTED`；`NEED_MORE` → `NEED_MORE`；
- 成功 `200 { claimId, status, reviewId }`；写审计；
- 错误：`409 REVIEW_DECIDED`（重复决定）、`403 FORBIDDEN`（无审核权限）、`422 VALIDATION_FAILED`（缺理由）。

#### GET /claims/{id}/evidences（#27，R3/R4）

**必须先写审计、再返回**：审计写入失败 → `503 AUDIT_FAILED`，`data=null`。成功返回 `[{ evidenceId, type, description, submittedAt, downloadUrlValidUntil }]`（不直接内联二进制）。下载另走 `GET /files/{fileId}/url`（同样先审计后签发，≤5 分钟）。

### 3.8 交付

#### POST /custody-records/{id}/handover（#21，R3）

请求体：

```json
{
  "claimId": null,
  "verificationMethod": "校园卡+特征核对",
  "recipientChecked": true,
  "secondConfirm": true,
  "note": "现场领取"
}
```

守卫（全部满足才允许）：

1. `CustodyRecord.status = IN_STORAGE`；
2. 核验成立：`claimId` 存在且 `APPROVED`，或现场核验已完成（无申请路径需 `verificationMethod` 与服务端核验记录，关联结构见 X06 待定）；
3. 无未结争议（`dispute.status = OPEN` 则拒绝）；
4. 无其他阻塞/冲突申请（`PENDING / NEED_MORE` 申请存在则拒绝，具体集合见 X08 待定）；
5. `secondConfirm = true`；R3 本点权限。

成功：`201 { handoverId, custodyRecordId, status: "CLAIMED", handedOverAt, handedOverBy }`；同事务写 `HandoverRecord + CustodyEvent + AuditLog`，外部通知提交后发送。
错误：

| 场景 | 状态码 / code |
|---|---|
| 已领取（再次交付） | `409 ALREADY_CLAIMED`，`data.existingHandoverAt`，原记录不变 |
| 并发交付 | `409 HANDOVER_CONFLICT`（唯一约束/版本条件拦截，仅一次成功） |
| 争议未结 | `409 BLOCKED_BY_DISPUTE` |
| 有其他阻塞申请 | `409 BLOCKED_BY_APPLICATION` |
| 未入库/未核验/已处置 | `409 INVALID_STATE` / `422 NOT_VERIFIED` / `409 ALREADY_DISPOSED` |
| 无交付权限/跨点 | `403 FORBIDDEN` / `403 OUT_OF_SCOPE` |
| 审计失败 | `503 AUDIT_FAILED`（不写交付） |

### 3.9 通知

#### GET /notifications（#30，R2 本人）

参数 `unreadOnly=true`、`page/pageSize`；返回 `{ items: [ { notificationId, eventType, channel, deliveryStatus, readAt, createdAt, title, body, link } ], unreadCount }`。
`features.notifications.inApp=false` 时返回空集（不报错）。

#### POST /notifications/{id}/read（#31）

本人标记已读；`200 { readAt }`；他人 `404`。

#### PUT /me/notification-preferences（#32，R2）

请求体 `{ "channels": { "inApp": true, "email": false, "sms": false } }`；未经用户同意不得外发；`features.notifications.external=false` → 外部渠道一律 `422 RULE_DISABLED`（TBC-04）。

### 3.10 治理

#### POST /reports（#33，R2/R3）

请求体 `{ "targetType": "LOST_POST | FOUND_POST", "targetId", "type": "FAKE | PRIVACY | HARASSMENT | OTHER", "description" }`。
- 目标已下架/不存在 → `404 NOT_FOUND`（或 `409` 亦可，统一为 404）；
- 同用户重复举报 → `200 { reportId, merged: true, count }`（合并计数，不新增单）；
- 成功 `201 { reportId, status: "PENDING" }`；`rate limit` `429`。
- 举报人身份对外不可见。

#### POST /reports/{id}/resolve（#35，R4）

请求体 `{ "decision": "TAKE_DOWN | REJECT", "reason": "…" }`；`TAKE_DOWN` 时写 `FoundItemPost/LostItemPost.status=已下架` 与 `AuditLog`，保留原内容与处理历史；重复决定 `409`；无权 `403`。

#### POST /admin/contents/{type}/{id}/restore（#36，R4）

请求体 `{ "reason" }`；恢复按 `previousStatus` 回下架前状态（S03 P5）；无保存依据时 `422 RESTORE_STATE_UNKNOWN`；写审计。

### 3.11 管理与审计

- `GET /admin/users`：R4，支持 `keyword/page`；返回脱敏账号列表。
- `GET /admin/audit-logs`：R4，参数 `action、targetType、actor、from、to、page`；**只读**；返回 `{ items: [ { logId, actor, action, targetId, result, occurredAt } ] }`。
- `GET/POST/PUT /admin/storage-locations`、`POST /admin/storage-locations/{id}/verify`：R4 维护点位，`verify` 把 `verificationStatus` 置 `VERIFIED`；已核实点位才可被公开查询与移交渠道展示。

---

## 4 关键语义与错误码对照（供评审）

| 业务动作 | 允许 | 拒绝 | 留痕 |
|---|---|---|---|
| 登记 | R3 本点；`Idempotency-Key`；唯一编号 | 非本点 `403`；重试耗尽 `409`；未配置字段 `422` | `CustodyRecord` + `CustodyEvent` + `AuditLog` |
| 接收确认（隐含于登记） | `POST /custody-records` 成功即入「已入库」 | 无 | 同上 |
| 审核 | R3；非自审；三决定均创建 `ClaimReview` | 自审 `403`；无理由 `422`；重复 `409` | `ClaimReview` + `AuditLog` |
| 交付 | R3 本点；守卫 5 条 | `409 ALREADY_CLAIMED / HANDOVER_CONFLICT / BLOCKED_BY_DISPUTE / BLOCKED_BY_APPLICATION` | `HandoverRecord` + `CustodyEvent` + `AuditLog` |
| 争议 | R3 发起；R4 裁定 | 利益冲突 `403`；重复裁定 `409` | `ClaimDispute` + `CustodyEvent` + `AuditLog` |
| 处置 | R3 发起、R4 审批（异人）；规则已配置 | 同人 `403`；规则未配置 `422`；阻塞 `409` | `ItemDispositionRecord` + 审计 |
| 通知 | 事件 + 接收人 + 渠道分别记录；授权后外发 | 未授权 `422 RULE_DISABLED`；失败不回滚业务 | `Notification` |
| 治理 | R4 核查/下架/恢复 | 无权 `403`；已下架不可举报 `404`；重复合并 | `ContentReport` + `AuditLog` |

**第二次交付为什么被拒绝**：`HandoverRecord` 对 `CustodyRecord` 最多一条有效交付（类图 1–0..1），`POST /handover` 先按登记行锁读取状态；已 `CLAIMED` 返回 `409 ALREADY_CLAIMED`，并发情况下唯一约束/版本条件拦截，返回 `409 HANDOVER_CONFLICT`，原交付记录与时间不变。

---

## 5 与需求的追溯

| FR | 端点 | AC 关键点 |
|---|---|---|
| FR-01/16 | #8、#9 | 必填校验、遮蔽、非本人 403 |
| FR-02/03 | #4、#5 | 白名单字段、未接收不展示地点 |
| FR-04 | #12 | 公开/私有字段分离 |
| FR-05 | #6、#40–#43 | 已核实点位、待核实提示 |
| FR-06 | #13 | 本人回执查询、通知失败不影响 |
| FR-07/08/21 | #14–#17 | 编号唯一、重试、库存本点、时间线 |
| FR-09 | #7 | 证明类型清单、隐私提示 |
| FR-10/12/23 | #22–#27、#37–#39 | 先审计后返回、自审 403、白名单、鉴权矩阵 |
| FR-11 | #21 | 守卫五条、409、唯一交付 |
| FR-13/25 | #30–#32 | 站内/外部分渠道，开关，失败隔离 |
| FR-14/15 | #18–#20、#28–#29 | 异人裁定/审批、规则未配置拒绝 |
| FR-17 | #10、#11 | 线索仅寻找中可提交、敏感拦截 |
| FR-18–20 | #22–#25 | 开关默认关、补证、本人隔离 |
| FR-22 | #33–#36 | 重复合并、下架留痕、按 previousStatus 恢复 |
| FR-24 | — | 复用 #4/#5 等业务接口，另测时延/易用（无独立接口） |

---

## 6 与设计输入的一致性检查

| 设计输入要求 | 本文对应 | 状态 |
|---|---|---|
| 拒绝第二次交付 | #21 `409 ALREADY_CLAIMED` + 唯一约束 | ✅ |
| 守卫含争议与阻塞申请 | #21 守卫 3/4 | ✅（阻塞集合 X08 待定，错误分支已留） |
| 先审计后返回材料 | #26/#27 + `GET /files/{id}/url` | ✅（审计失败 503） |
| 登记换号不重复落库 | #14 `Idempotency-Key` + 服务端重试 | ✅（耗尽 409） |
| 权限为角色+本人+本点+状态 | §1.2、§2 | ✅ |
| 通知分渠道独立记录 | §1.3/§3.9（尚需与类图字段统一） | ⚠ 记录粒度待裁决（X09） |
| 未核实点位不承诺服务 | #6 `verified=false` | ✅ |
| 现场无申请核验 | #21 `claimId:null` + `verificationMethod` | ⚠ 关联结构 X06 待定 |
| 处置规则未配置不处置 | #28 `422 RULE_NOT_CONFIGURED` | ✅ |
| 开放问题不写死 | §1.7 开关、§6 待决 | ✅ |

---

## 7 后续步骤

1. 评审后按本文生成 `docs/api/openapi.yaml`（OpenAPI 3，Springdoc 对照）；
2. 与 ER 设计联调：表名/字段名对齐（宋新悦负责），确认 `CustodyRecord`、`HandoverRecord`、`Notification` 的唯一约束；
3. 与架构设计对齐模块与事务边界（徐千顺负责）；
4. 待 X06/X08/X09 等裁决后，回填 `claimId` 可空、阻塞申请集合、通知记录粒度；
5. 测试用例按 AC 编号回填（TC-<FR>-<序号>）。
