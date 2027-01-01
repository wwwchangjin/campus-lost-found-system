# 校园失物招领与暂存认领系统——API 接口设计与正式契约

| 项目 | 内容 |
|---|---|
| 文档版本 | v1.3 候选稿（OpenAPI 1.3.0-rc.1），基于 2026-12-23 的 v1.2 |
| 日期 | 初稿 2026-12-22，本次核对 2027-01-01 |
| 负责人 | 孟圣雨（API 接口设计） |
| 依据 | SRS v3.0、分析规约与矩阵 v1、[设计输入](design-input-v0.1.md)、[技术选型](technical-options.md)、[架构设计](architecture-design.md)、[ER 设计](er-design.md)、`models/sequence/README.md`（D01～D13）、`docs/requirements/use-cases.md`；历史 Review：宋新悦（sxy0616，PR #65） |
| 技术栈 | Vue 3 + TypeScript / Java 21 + Spring Boot / PostgreSQL / Spring Security（同源会话 + CSRF）/ OpenAPI 3 |
| 状态 | **M1 补充契约（待评审）**。机器可读契约：[docs/design/api/openapi.yaml](api/openapi.yaml) / [openapi.json](api/openapi.json)；逐端点的字段、必填与响应结构以 OpenAPI 为准，本文保留设计理由、统一约定与关键业务语义 |

> **v0.2 修订说明（response to review）：** ① 证明材料改为**服务端代理、逐次鉴权与审计**（去除签名直链）；② `GET /public/storage-locations` 改为 R2+；③ 补 R3 本点维护点位权限；④ 修正争议 `MAINTAIN` 的状态/响应矛盾并移除误加的 `422 RULE_DISABLED`；⑤ 补管理员直接核查/下架入口（不伪造举报单）；⑥ 补 R3/R4 的申请列表；⑦ 补全错误码表与英文枚举约定；⑧ 补公布过滤规则、发布权限说明、补证不限次说明、角色变更审计字段。
> **v1.3 候选稿** 依据 [#106](https://github.com/wwwchangjin/campus-lost-found-system/issues/106)、[#115](https://github.com/wwwchangjin/campus-lost-found-system/pull/115) 与 [#128](https://github.com/wwwchangjin/campus-lost-found-system/pull/128) 的 `LostMaintenance`，追加操作 48，并对齐操作 9 的状态约束。沿用前 47 个编号和服务前缀。由王长今补录，待接口负责人及非作者复核，TBC-08 尚无正式结论。

> **v1.0 修订说明（第15周）：** 由草稿升级为正式契约：生成 OpenAPI 3.0.3（47 个操作、145 个 Schema）与同内容 JSON；逐端点补齐请求参数/请求体、成功响应与错误响应；权限以 `x-required-roles` 与说明双重标注；非 GET 请求统一声明 `X-CSRF-TOKEN`，幂等写操作声明 `Idempotency-Key`；字段与英文枚举同 `docs/design/er-design.md`、架构设计核对。

> **v1.1 修订说明（宋新悦二轮 Review 后续）：** 补 `displayName`（对应 ER `display_name`，替换原 `name`）；补 `FileStatus`/`fileStatus`、`previousStatus`（ER `previous_status`）、`StorageVerificationStatus`、`ItemTipStatus`、`FilePurpose`、`RoleCode` 枚举；`ClaimSummary`/`ClaimDetail` 暴露 `version`，审核请求可带 `version`（不一致 `409 VERSION_CONFLICT`）；ERP `file_object` 软删语义（`DELETED` 不可再取内容）写入契约；补全 §1.8 枚举表。

> **v1.2 修订说明（二轮 Review 阻塞项）：** 修正 `UserSession` 的 required 为 `displayName`（登录与 `/auth/me` 响应按新字段通过校验）；审核请求的 `version` 改为**必填**，取审核页读取时的 `ClaimDetail.version`，补证或状态变化后旧版本提交返回 `409 VERSION_CONFLICT` 且不新增 `ClaimReview`。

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
- 角色：`R1 访客`（未登录）、`R2 普通用户（师生）`、`R3 暂存点工作人员`、`R4 系统管理员`。失主/拾得者/认领申请人都是 `R2` 的业务身份，不单独建账号。**R4 不是「全权角色」**：只读/审批/裁定等范围按本文逐端点标注。
- 鉴权在**服务端**执行，前端隐藏按钮不算控制。权限判定组合：角色 + 本人（`ownerId`）+ 本点（`storageLocationId`）+ 对象状态 + 字段白名单。
- 角色变更在**下一次请求**生效（无缓存延迟）。
- 无权限返回 `403`，响应体**不包含**目标对象任何字段；未登录返回 `401`（前端跳转登录页）。
- **发布权限**：`POST /lost-posts`、`POST /found-posts` 暂仅开放 R2；R3 能否发布按 SRS §2.5 与 TBC-02 确认（设计输入 §4 已注明「R3 发布资格与 FR-04 前置差异按 TBC-02 确认」），确认后再加角色。

| 能力 | R1 | R2 | R3 | R4 |
|---|---|---|---|---|
| 浏览/检索公开信息、查看归属证明指引 | ✅ | ✅ | ✅ | ✅ |
| 查看移交渠道（需登录） | – | ✅ | ✅ | ✅ |
| 发布寻物/招领、本人维护、提供线索 | – | ✅ | ✅（线索；发布按 TBC-02） | – |
| 提交/补证认领申请、查看本人申请 | – | ✅ | – | – |
| 待审申请列表、审核证据 | – | – | ✅（本点） | 只读 + 复核 |
| 暂存登记、接收确认、库存查询、经手记录、交付 | – | – | ✅（本点） | 只读 |
| 维护暂存点（新增/编辑） | – | – | ✅（本点） | ✅ |
| 核实暂存点 | – | – | – | ✅ |
| 争议发起 / 裁定；处置发起 / 审批；下架/恢复信息 | – | – | 发起 / 下架候选 | ✅（裁定、审批、下架、恢复） |
| 角色管理、审计日志、举报队列 | – | – | – | ✅ |

> 下架/恢复按设计输入：R4 管理员为直接核查与下架/恢复的授权角色；R3 仅发起争议与处置申请，不直接下架公开信息。

### 1.3 统一错误模型

**HTTP 状态码 + 业务 `code` 双层表达**：HTTP 表达可分类语义，`code` 表达具体原因。下表为**完整业务码清单**，正文出现的所有 `code` 均在此表登记（新增码须同步本表）。

| HTTP | code | 含义 / 典型场景 |
|---|---|---|
| 400 | `BAD_REQUEST` | 参数格式错误、JSON 解析失败 |
| 401 | `AUTH_REQUIRED`、`AUTH_INVALID` | 未登录 / 凭据错误 |
| 403 | `FORBIDDEN` | 无该操作权限 |
| 403 | `NOT_OWNER` | 非本人维护/查询本人资源 |
| 403 | `OUT_OF_SCOPE` | 跨暂存点访问 |
| 403 | `SELF_REVIEW_FORBIDDEN` | 审核人 = 申请人（BR-10-4） |
| 403 | `SELF_APPROVAL_FORBIDDEN` | 处置审批人 = 发起人（BR-15-1） |
| 403 | `CSRF_INVALID` | CSRF 令牌缺失或不匹配 |
| 404 | `NOT_FOUND` | 对象不存在；对他人资源也统一 404，避免探测 |
| 409 | `FILE_IN_USE` | 文件已被帖子、线索或证据引用，拒绝删除 |
| 409 | `IDEMPOTENCY_CONFLICT` | 幂等键相同但请求体不同 |
| 409 | `NUMBER_RETRY_EXHAUSTED` | 登记编号冲突重试 ≤3 次仍冲突（不落库、不发成功回执） |
| 409 | `HANDOVER_CONFLICT` | 并发交付冲突（唯一约束/版本条件），仅一次成功 |
| 409 | `ALREADY_CLAIMED` | 物品已领取，再次交付被拒（原记录不变） |
| 409 | `ALREADY_DISPOSED` | 物品已处置 |
| 409 | `BLOCKED_BY_DISPUTE` | 存在未结争议，暂停交付/处置 |
| 409 | `BLOCKED_BY_APPLICATION` | 存在其他阻塞/冲突申请 |
| 409 | `DUPLICATE_IN_PROGRESS` | 同用户同物品已有进行中申请 |
| 409 | `NOT_CLAIMABLE` | 物品当前状态不可受理认领（已交付/争议/已处置） |
| 409 | `ALREADY_DISPUTED` | 该物品已存在未结争议 |
| 409 | `ALREADY_RESOLVED` | 争议已裁定，重复裁定被拒 |
| 409 | `REVIEW_DECIDED` | 审核已作出决定，重复/冲突决定被拒 |
| 409 | `ALREADY_PROCESSED` | 处置申请已审批 |
| 409 | `ALREADY_TAKEN_DOWN` | 信息已被下架，不能再修改 |
| 409 | `NOT_ACCEPTING_TIPS` | 信息非「寻找中」，不接受新线索 |
| 409 | `INVALID_STATE` | 当前状态不允许该操作（未入库/未核验等） |
| 409 | `VERSION_CONFLICT` | 乐观锁版本冲突（可带最新版本号） |
| 409 | `LAST_ADMIN` | 不能撤销唯一管理员 |
| 422 | `VALIDATION_FAILED` | 字段校验失败，`errors` 逐字段说明 |
| 422 | `SENSITIVE_CONTENT` | 内容含证件号/完整学号/联系方式等，须先遮蔽 |
| 422 | `RULE_DISABLED` | 功能开关未启用（在线认领/外部通知/举报入口等） |
| 422 | `RULE_NOT_CONFIGURED` | 规则未配置（保管期限/处置审批规则等） |
| 422 | `INVALID_TRANSITION` | 非法状态转移（非「需补充」补证等） |
| 422 | `NOT_VERIFIED` | 交付前核验尚未完成 |
| 422 | `RESTORE_STATE_UNKNOWN` | 无下架前状态依据，无法恢复 |
| 429 | `RATE_LIMITED` | 限流（发布 10 条/24h、线索 5 条/24h、举报 3 次/24h，拟议） |
| 500 | `INTERNAL_ERROR` | 未预期异常（不返回堆栈） |
| 503 | `AUDIT_FAILED` | 审计写入失败——拒绝返回材料/引用/下载链接，或拒绝写操作 |
| 503 | `DEPENDENCY_UNAVAILABLE` | 外部依赖（认证/存储/消息）不可用 |

**规则：**

1. `422 VALIDATION_FAILED` 的 `errors` 必须是 `[{ "field": "lostLocation", "code": "REQUIRED", "message": "遗失地点必填" }]`，前端可逐字段定位。
2. 错误响应**不得**包含私有字段、他人隐私、堆栈或数据库信息；`message` 面向用户。
3. 对他人资源统一返回 `404`（不暴露存在性）；`403` 用于已定位到自身范围之外的操作（如跨点、自审、自审批准）。
4. 审计失败返回 `503 AUDIT_FAILED`：**材料内容/引用/链接一律不返回**；写操作整体回滚。

### 1.4 幂等、并发与事务

| 写操作 | 幂等键 | 重复请求结果 |
|---|---|---|
| `POST /custody-records`（登记） | 必填 `Idempotency-Key`（请求级 UUID） | 同一键返回**同一** `recordId` 与 `registrationNo`，不新增记录；编号冲突由服务端重试（≤3 次拟议），耗尽返回 `409 NUMBER_RETRY_EXHAUSTED`，且不写成功回执/经手 |
| `POST /custody-records/{id}/handover`（交付） | 必填 | 同一键返回原交付结果；不同键再次交付返回 `409 ALREADY_CLAIMED`（保留原交付记录） |
| `POST /claims/{id}/review`（审核） | 必填 | 同一决定重复提交幂等；不同决定返回 `409 REVIEW_DECIDED` |
| `POST /disputes/{id}/resolve`、`POST /dispositions/{id}/approve`、`POST /reports/{id}/resolve` | 必填 | 同上；重复提交返回原结果；状态不允许返回 `409` |

- 同一登记上的申请、补证、审核、争议、交付和处置均先锁登记，再复查状态与关联，结合版本条件和唯一约束防止重复写入。
- 同键重放先校验当前授权、操作者、实际目标及请求内容。数据库侧拟在业务事务内保存原结果，详见 [ER §7](er-design.md) 和[联审记录](database-alignment.md)。
- 任一必要写入失败（交付记录、经手、审计）则**整体回滚**，冲突方不得留下成功经手事实。
- 并发交付只有一次成功；失败方 `409 HANDOVER_CONFLICT`，`data = { "existingHandoverAt": "…", "handedOverBy": "…" }`（不含私密信息）。
- 登记编号重试与请求绑定：同一 `Idempotency-Key` 重放不产生第二次登记；重试耗尽时不写 `CustodyEvent`。

### 1.5 字段与隐私

- **公开字段白名单**：`GET /public/**` 只返回 `id、类别、时间、地点、公开描述、状态、更新时间、核实点位、领取指引`；**永不返回**联系方式、独有特征（`privateFeatures`）、库位、证明材料、审核内部备注。
- `privateFeatures`、联系方式只对 `R3/R4` 按需返回，或经授权材料接口返回。
- 审计日志、证明材料访问、角色变更等敏感响应不缓存（`Cache-Control: no-store`）。
- 错误与日志脱敏：手机号中间四位、证件号、口令不落日志。
- 公开检索的过滤规则（#4）：排除 **已下架、已处置、命中非公开字段** 的记录；「已找回」默认不进入「寻找中」筛选（BR-02-1、AC-02-3）。

### 1.6 文件与材料（以设计输入 §3 为准）

**公开图片与证明材料分开存储、分开访问。**

| 用途 | 上传 | 访问方式 | 鉴权与审计 |
|---|---|---|---|
| `PUBLIC_IMAGE`（直接关联帖子） | `POST /files` | 信息公开后，经 `GET /files/{id}/content` 提供（可缓存、可 ETag） | 仅当关联信息已公开、或本人/工作人员可见；不含任何私密信息 |
| `PUBLIC_IMAGE`（线索配图） | `POST /files` | `post_image.target_type=ITEM_TIP` | 仅 LOST_POST、FOUND_POST 直接关联的公开帖子配图允许匿名读取。ITEM_TIP 线索图片每次读取（含 Range）均按 #11 校验，仅寻物帖发布者本人、R3、R4 可读，其他请求统一 404，响应使用 Cache-Control: private, no-store。父帖公开不改变线索权限。 |
| `EVIDENCE`（归属证明材料） | `POST /files` | **只能经服务端代理** `GET /files/{id}/content` 预览/下载 | **每次请求**（含重复下载、Range 断点续传）都用当前会话核对访问者、角色、本点范围及材料与核验对象的关联；授权通过后先写审计（访问人、材料标识、时间、操作），确认当次审计成功后才从私有桶读取并返回；鉴权或审计失败不返回内容、引用或链接 |

- **客户端不能凭旧链接直接读取原件**：不签发可独立访问的对象存储 URL；`EVIDENCE` 的响应 `Cache-Control: no-store`，支持 `Range` 仅为断点续传，每一段请求重新鉴权并写一条审计。
- 验收（设计输入 §3）：重复访问两次 → 两条审计；撤权后重试 → 被拒绝。
- 限制：图片 JPEG/PNG ≤10 MB；材料 PDF/JPEG/PNG ≤10 MB；不信任原始文件名；不返回存储桶信息。
- `DELETE /files/{id}`：仅本人未关联文件可删。
- `GET /files/{id}/content`：`disposition=inline|attachment`；`EVIDENCE` 不得 inline 到公开页面。

### 1.7 功能开关（与 TBC 对应）

| 开关（配置项） | 默认 | 未启用时返回 | 对应 |
|---|---|---|---|
| `features.claims.enabled` | 关（TBC-06） | `422 RULE_DISABLED` | 在线认领 UC-18～20 |
| `features.notifications.inApp` | 关（TBC-04） | 不生成通知，接口返回空集 | UC-13 |
| `features.notifications.external` | 关（TBC-04） | `422 RULE_DISABLED` | UC-25 |
| `features.disposition.enabled` | 关（TBC-03） | 处置入口 `422 RULE_NOT_CONFIGURED` | UC-15 |
| `features.reports.enabled` | 待审（TBC-11） | `422 RULE_DISABLED` | UC-22 举报入口 |

> 开关关闭时，已存在的争议仍阻断交付——**争议锁定不因模块关闭而放行**（设计输入 §2）。管理员直接核查/下架（#37）不依赖举报入口开关。

### 1.8 枚举取值约定（与 ER / 建模约定统一）

| 枚举 | 取值（英） | 说明 |
|---|---|---|
| `RoleCode` | `R1` / `R2` / `R3` / `R4` | 访客/普通用户/暂存点工作人员/管理员；沿用 SRS §2.5 的 R 编号 |
| `SearchStatus`（寻物进度） | `SEARCHING` / `FOUND` / `CLOSED` / `TAKEN_DOWN` | 寻找中 / 已找回 / 已关闭 / 已下架 |
| `PublicationStatus`（招领可见性） | `PUBLISHED` / `PENDING_VERIFY` / `TAKEN_DOWN` | 已发布 / 待核实 / 已下架；恢复按 `previousStatus` |
| `CustodyStatus`（实物，S01 枚举） | `IN_STORAGE` / `DISPUTED` / `CLAIMED` / `DISPOSED` | 已入库 / 争议待复核 / 已领取 / 已处置 |
| 展示派生值（非存储） | `NOT_RECEIVED` / `PENDING_VERIFY` | 未确认接收 / 已登记待核实，仅用于详情展示 |
| `ClaimStatus` | `PENDING` / `NEED_MORE` / `APPROVED` / `REJECTED` / `EXPIRED` | 待审核 / 需补充 / 通过 / 不通过 / 已失效 |
| `ReviewDecision` | `APPROVE` / `REJECT` / `NEED_MORE` | 通过 / 不通过 / 需补充（三种都建 `ClaimReview`） |
| `DisputeStatus` | `OPEN` / `RESOLVED` | 待复核 / 已裁定；`MAINTAIN` 后仍为 `OPEN` |
| `DisputeResolution` | `MAINTAIN` / `REJECT_ALL` / `APPROVE_ONE` | 维持 / 驳回全部 / 确认某一申请 |
| `DispositionStatus` | `PENDING_APPROVAL` / `DISPOSED` / `REJECTED` | 待审批 / 已处置 / 已驳回 |
| `NotificationChannel` | `IN_APP` / `EMAIL` / `SMS` / `WECHAT` | 记录粒度见 X12 |
| `DeliveryStatus` | `PENDING` / `SENT` / `FAILED` / `RETRYING` | 站内阅读用 `readAt` 另记 |
| `ReportStatus` | `PENDING` / `TAKEN_DOWN` / `REJECTED` | 待核查 / 已下架 / 已驳回 |
| `StorageVerificationStatus` | `PENDING` / `VERIFIED` | 暂存点待核实 / 已核实 |
| `FilePurpose` | `PUBLIC_IMAGE` / `EVIDENCE` | 公开配图 / 归属证明材料 |
| `FileStatus` | `ACTIVE` / `DELETED` | 可读取 / 软删除（不可再取内容） |
| `ItemTipStatus` | `NEW` | 线索新建；其余取值待 TBD-06 确认 |
| `AccountStatus` | 待确认（暂以 string 保留） | ER §6 未定英文取值；不虚构枚举 |

> **统一口径：** 英文枚举暂以本表为准；ER 设计定稿后若调整命名，以 ER 与建模约定的统一表为准并同步本文。`REJECT_ALL` 会使申请 `REJECTED`，争议最终 `RESOLVED`；`MAINTAIN` 时争议保持 `OPEN`、申请不变、物品保持 `DISPUTED`。

> **字段映射：** ER `display_name` ↔ API `displayName`；ER `previous_status` ↔ 管理处置响应 `previousStatus`（内部保存，不对外公开详情）；ER `file_object.status` ↔ 上传响应 `fileStatus`（软删后 `DELETED` 不可再取内容）。

---

## 2 端点总表

| # | 方法 | 路径 | 权限 | 对应 UC / FR |
|---|---|---|---|---|
| 1 | POST | `/auth/login` | R1 | UC-23 / FR-23 |
| 2 | POST | `/auth/logout` | R2–R4 | UC-23 |
| 3 | GET | `/auth/me` | R2–R4 | UC-23 |
| 4 | GET | `/public/items` | R1 | UC-02 / FR-02 |
| 5 | GET | `/public/items/{id}` | R1 | UC-03 / FR-03 |
| 6 | GET | `/public/storage-locations` | **R2**（已登录拾得者） | UC-05 / FR-05 |
| 7 | GET | `/public/evidence-guidance` | R1 | UC-09 / FR-09 |
| 8 | POST | `/lost-posts` | R2（R3 按 TBC-02） | UC-01 / FR-01 |
| 9 | PATCH | `/lost-posts/{id}` | R2（本人） | UC-16 / FR-16 |
| 10 | POST | `/lost-posts/{id}/tips` | R2/R3 | UC-17 / FR-17 |
| 11 | GET | `/lost-posts/{id}/tips` | 本人 / R3 / R4 | UC-17 |
| 12 | POST | `/found-posts` | R2（R3 按 TBC-02） | UC-04 / FR-04 |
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
| 24 | GET | `/claims` | R2（`mine=true`）；R3/R4（`status=`） | UC-20 / UC-10 |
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
| 37 | POST | `/admin/contents/{type}/{id}/takedown` | R4 | UC-22 |
| 38 | GET | `/admin/users` | R4 | UC-23 / FR-23 |
| 39 | PUT | `/admin/users/{id}/roles` | R4 | UC-23 |
| 40 | GET | `/admin/audit-logs` | R4 | NFR-SEC-04 |
| 41 | GET | `/admin/storage-locations` | R4 | UC-05 / FR-05 |
| 42 | POST | `/storage-locations` | **R3（本点）/ R4** | UC-05 |
| 43 | PUT | `/storage-locations/{id}` | **R3（本点）/ R4** | UC-05 |
| 44 | POST | `/admin/storage-locations/{id}/verify` | R4 | UC-05 |
| 45 | POST | `/files` | R2/R3/R4 | 通用 |
| 46 | GET | `/files/{id}/content` | 按关联授权（公开帖子配图 R1；线索按 #11；材料 R3/R4 逐次审计） | UC-10 / FR-12 |
| 47 | DELETE | `/files/{id}` | 本人 | 通用 |
| 48 | GET | `/lost-posts` | R2（仅本人） | UC-16 / FR-16、FR-23 |

> **端点数 48。** 管理员直接核查/下架用 #37（不依赖举报单、不伪造 `ContentReport`）；举报处置仍用 #35。R3 能维护本点点位信息，**核实只能 R4**（#44）。`/admin/**` 仅 R4。

---

## 3 端点详述

### 3.1 认证与账户

#### POST /auth/login

| 项 | 内容 |
|---|---|
| 权限 | 匿名 |
| 请求体 | `{ "identity": "学号/工号", "credential": "口令" }` |
| 成功 | `200`，`Set-Cookie: JSESSIONID`；`data = { userId, displayName, roles: ["R2"], mustChangePassword: false }` |
| 失败 | `401 AUTH_INVALID`（不区分账号不存在/口令错误）；连续 5 次失败后 `429` 并锁定 15 分钟（BR-23-5，拟议） |
| 说明 | 校园认证不可用时降级为白名单登录，响应中 `data.authMode = "WHITELIST_FALLBACK"`（FR-23 A1） |

#### GET /auth/me

返回 `{ userId, displayName, roles, authMode }`；未登录 `401`。角色变更在下一次请求生效。`displayName` 为必填字段（值可为 null，是否要求非空见 TBC-01），对应 ER `display_name`。

#### PUT /admin/users/{id}/roles（#39）

请求体 `{ "roles": ["R3"], "reason": "…" }`；仅 R4。成功 `200 { userId, roles }`；目标为最后一个管理员且将撤销其 R4 → `409 LAST_ADMIN`。
**审计**：写入一条 `AuditLog`，字段包含 `actor`、`targetId`、**变更前角色**、**变更后角色**、`reason`、`occurredAt`，可通过 #40 回查（设计输入 §3 要求）。

### 3.2 公开查询

#### GET /public/items（#4）

查询参数：

| 参数 | 类型 | 说明 |
|---|---|---|
| `type` | `lost` / `found` | 可选；默认两者 |
| `category` | string | 物品类别（生活用品/证件/电子产品/随身/学习/其他） |
| `from` / `to` | ISO 时间 | 时间范围（遗失/发现时间） |
| `location` | string | 地点关键词 |
| `keyword` | string | 关键词（≤50 字符） |
| `page` / `pageSize` | int | 分页 |

**过滤规则（BR-02-1、AC-02-3）：** 只返回可公开记录，**排除已下架、已处置、命中非公开字段的记录**；「已找回」默认不进入「寻找中」筛选（`type=found` 或显式状态查询可见）。
响应 `200`：`data = { items: [ { id, type, category, time, location, summary, status, updatedAt } ], page, pageSize, total }`。**不返回** `privateFeatures`、联系方式、库位、证据。
错误：`422 VALIDATION_FAILED`（时间倒置、类别非法）；无匹配 `200 + []`。

#### GET /public/items/{id}（#5）

仅已登录的寻物帖发布者本人读取该帖时返回 version，供 #9 首次编辑使用。访客、非本人和招领帖响应省略该字段。详情响应使用 Cache-Control: private, no-store，禁止共享缓存。

**详情配图**（[任务 #103](https://github.com/wwwchangjin/campus-lost-found-system/issues/103)、[实现 #104](https://github.com/wwwchangjin/campus-lost-found-system/pull/104)）：成功响应的 `data.images` 必返，元素为 `fileId`（UUID）。仅返回该帖直接关联且状态为 `ACTIVE`、用途为 `PUBLIC_IMAGE` 的文件，按 `sort_order` 升序，同序按 `image_id` 升序。无符合条件的配图时返回 `[]`。列表（#4）不返回该字段。

即使父帖公开，详情也不返回线索图（`ITEM_TIP`）、证明材料、存储键或直链。读取图片内容走 #46，按当前可见性重新鉴权。

响应 `200` 的 `data` 示例：

```json
{
  "id": "4f4c6bd0-df90-4e17-90fe-078b5a49d03a",
  "type": "found",
  "category": "电子产品",
  "time": "2026-12-14T09:00:00+08:00",
  "location": "图书馆二楼",
  "summary": "拾到一副黑色耳机",
  "status": "PUBLISHED",
  "updatedAt": "2026-12-15T09:30:00+08:00",
  "images": [
    "bc9e34c2-20f7-4be1-a8d6-3aee85205515",
    "161080ac-cbc5-445c-ab3a-77c0206c54f8"
  ],
  "custody": {
    "state": "NOT_RECEIVED"
  }
}
```

- `custody.state = IN_STORAGE` 才返回 `storagePoint / pickupLocation / serviceHours / pickupHint`（时段缺失时 `serviceHours=null`，前端提示「服务时段待核实」）；`DISPUTED` 返回「暂停交付」，不返回领取指引；`CLAIMED/DISPOSED` 不再返回领取指引。
- 未关联登记时 `state = NOT_RECEIVED`，**不得**出现虚构地点或时段（AC-03-2）。
- `custody` 状态为派生展示，不新增 `CustodyRecord` 状态枚举。

#### GET /public/storage-locations（#6，**R2**）

需登录（未登录 `401`）。仅已登录拾得者可查移交指引（设计输入 §4 UC-05 查询）。
返回 `{ items: [ { id, name, address, serviceHours, verified: true|false, acceptsStorage: true|false } ], hint }`。
- 仅 `verified=true` 且 `acceptsStorage=true` 的点位进入移交候选；
- **没有已核实点位时**：`items=[]` 且 `hint="暂存点信息待核实"`（不是普通空列表）；
- 时段缺失时 `serviceHours=null` + `hint="服务时段待核实"`；
- 不返回库位（`storagePlace`）。

#### GET /public/evidence-guidance（#7，R1）

返回 `{ types: ["未公开特征描述","外观描述","物品照片","购买记录","序列号/独特标记","使用痕迹或聊天记录"], privacyNotes: [ … ] }`。**不收集**身份证号、完整学号、设备口令。

### 3.3 寻物信息

#### POST /lost-posts（#8，R2；R3 按 TBC-02）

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

成功：`201 { id, status: "SEARCHING", publicPreview: {…} }`。
错误：`422 VALIDATION_FAILED`（逐字段）；`422 SENSITIVE_CONTENT`（描述含证件号/完整学号，须先遮蔽，`errors[].field="description"`）；`429 RATE_LIMITED`（24h >10 条）；`401`。

<a id="my-lost-posts"></a>

#### GET /lost-posts（#48，R2 本人）

“我的寻物”使用会话中的用户 ID。请求示例 `GET /api/v1/lost-posts?page=1`。只读请求沿用 Cookie 会话，不用 CSRF 令牌。即使附加他人的 `publisherId`，也只能读取本人记录。

| 项目 | 规则 |
| --- | --- |
| 分页 | `page` 为正 int32，省略或空串取 1。每页固定 10 条，不接受自定义页长 |
| 范围 | 先过滤本人、排除 `TAKEN_DOWN`，保留寻找中、已找回和已关闭。按 `updated_at DESC, post_id ASC` 排序后分页 |
| 正常响应 | 200，`Cache-Control: no-store`。在统一响应的 `data` 中返回 `items` 和布尔值 `hasNext`。最多取 11 条判断下一页，最多返回 10 条。越过末页返回空数组和 false |
| 字段 | 每条仅含 `id`（UUID）、`category`、`summary`、`status`、`updatedAt`。不返回联系方式、图片、发布者标识或编辑版本 |
| 异常 | 页码解析失败或 int32 溢出返回 400 `BAD_REQUEST`，非正数返回 422 `VALIDATION_FAILED`。未登录 401 `AUTH_REQUIRED`，无 R2 权限 403 `FORBIDDEN`，数据依赖不可用 503 `DEPENDENCY_UNAVAILABLE` |

示例仅展示 `data` 部分。

```json
{
  "items": [
    {"id":"00000000-0000-0000-0000-000000000011","category":"学习","summary":"蓝色笔记本","status":"FOUND","updatedAt":"2027-01-01T08:00:00Z"}
  ],
  "hasNext": false
}
```

操作 48 负责选帖，操作 5 读取本人详情的 `version`，再以操作 9 保存。访客搜索仍使用操作 4，其分页及状态过滤与本接口不同。

#### PATCH /lost-posts/{id}（#9，本人）

请求体：`{ "description"?, "status"?, "version" }`；`status ∈ SEARCHING/FOUND/CLOSED`。
`version` 必填，首次编辑取 #5 返回值，缺失返回 `422 VALIDATION_FAILED`。后续编辑使用最近成功更新的版本。

请求至少提供描述或状态之一。成功返回 `200 { id, status, updatedAt, version }`，保留最近 5 个历史版本。失去 R2 权限返回 403 `FORBIDDEN`，非本人返回 403 `NOT_OWNER`，记录不存在返回 404 `NOT_FOUND`。以下按本人持有效会话和 CSRF 令牌说明。

| 当前状态或条件 | 操作与结果 |
| --- | --- |
| `SEARCHING` | 可改为 `FOUND` 或 `CLOSED`。结束后退出默认检索，仍在本人列表中 |
| `SEARCHING`、`FOUND`、`CLOSED` | 可保持原状态更新描述。描述须非空、最多 1000 字符，敏感内容返回 422 `SENSITIVE_CONTENT` |
| `FOUND`、`CLOSED` | 禁止重开和两个结束状态互转。即使附带兼容字段 `confirm=true` 也返回 422 `INVALID_TRANSITION`。v1.2 的重开示例仅为 TBC-08 待评审方案 |
| `TAKEN_DOWN` | 拒绝修改，409 `ALREADY_TAKEN_DOWN` |
| 版本错误 | 负数或缺失返回 422 `VALIDATION_FAILED`，过期返回 409 `VERSION_CONFLICT`。重读详情后再编辑 |
| 审计失败 | 503 `AUDIT_FAILED`，正文、状态、版本、历史和审计同事务回滚 |

#### POST /lost-posts/{id}/tips（#10）

请求体 `{ "seenAt", "seenLocation", "description", "images"? }`。
成功 `201 { tipId, status: "NEW" }`；信息非「寻找中」→ `409 NOT_ACCEPTING_TIPS`；描述含联系方式/证件号 → `422 SENSITIVE_CONTENT`（服务端同样校验，不仅前端）；`429 RATE_LIMITED`（24h >5 条）。

#### GET /lost-posts/{id}/tips（#11）

仅发布者、R3、R4 可读；返回 `[{ tipId, seenAt, seenLocation, description, images, createdAt, status }]`；非授权用户 `404`。`status` 当前为 `NEW`（其余待 TBD-06）。

### 3.4 招领与回执

#### POST /found-posts（#12，R2；R3 按 TBC-02）

<a id="found-policy-m1"></a>

M1 演示方案（#22、#106，FR-04、FR-12）。请求体 `{ category, foundAt, foundLocation, publicDescription, privateFeatures?, images? }`。仅 R2 可提交，禁止客户端指定公开状态。公开前先检查地点与描述，独有特征也不得包含禁止收集的内容。

| 提交条件 | 响应及访客可见范围 |
| --- | --- |
| 敏感信息或疑似泄露独有特征 | 422 `SENSITIVE_CONTENT`，提示修改字段，不返回原文，不创建帖子 |
| 无图且自动公开开启，校验通过 | 201，`data.status=PUBLISHED`，`data.publicPreview` 为白名单预览；访客可检索与查看详情 |
| 保留图片或关闭自动公开，校验通过 | 201，`data.status=PENDING_VERIFY`，`data.publicPreview=null`；不进入公开检索，访客访问详情和图片均为 404 |

两种成功结果均返回 `data.id`。未登录 401，无 R2 权限 403，字段错误 422，文件已关联 409，超过寻物与拾物合计 10 条/24 小时返回 429。公开开关只影响新登记。登记不创建 `CustodyRecord`，未接收时 `custody.state=NOT_RECEIVED`。人工预审与正式公开策略仍待 TBC-11。

验证入口：`FoundPosts` / `PostRules` → `FoundAutoPublishTest`（M1-T01/T02/T03）、`ApplicationTest`（关闭策略和权限）、`frontend/e2e/posts.spec.ts`（移图、匿名检索及带图隔离，M1-T05）。

#### GET /found-posts/{id}/receipt（#13，本人）

返回：

```json
{ "foundPostId": "FP-…", "receipt": { "state": "NOT_RECEIVED | PENDING_VERIFY | RECEIVED", "storagePoint": null, "receivedAt": null, "storageLocationId": null } }
```

非本人 `403 NOT_OWNER`；通知失败不影响该查询（FR-06）。

### 3.5 暂存与经手

#### POST /custody-records（#14，R3 本点）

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
错误：`409 NUMBER_RETRY_EXHAUSTED`（重试 ≤3 次仍冲突；不落库、不发成功回执）；`422 VALIDATION_FAILED`；`403 OUT_OF_SCOPE`（非本点）；`401`；`503 AUDIT_FAILED`（审计写入失败，整体回滚）。

#### GET /custody-records（#15，R3 本点 / R4）

参数：`registrationNo`（精确）、`category`、`status`、`page/pageSize`；默认排除终态（`CLAIMED/DISPOSED`），可用 `includeTerminal=true` 查看；R3 只能看本点；跨点 `403 OUT_OF_SCOPE`。

#### GET /custody-records/{id}（#16）与 GET /custody-records/{id}/events（#17）

- 详情返回 `{ recordId, registrationNo, category, status, receivedAt, storageLocation, storagePlace(仅内部), eventsCount, claimsSummary }`。
- 事件时间线返回 `[{ eventId, type, handledBy, occurredAt, result }]`（只追加，按时间正序）。
- 越权/普通用户 `403`；跨点 `403 OUT_OF_SCOPE`。

### 3.6 争议与处置

#### POST /custody-records/{id}/disputes（#18，R3）

请求体：`{ "reason": "多人认领", "claimIds": ["CA-…"], "description"? }`。
成功 `201 { disputeId, status: "OPEN" }`，同时 `CustodyRecord` 置 `DISPUTED`，锁定交付。
错误：`409 ALREADY_DISPUTED`、`403 OUT_OF_SCOPE`、`422 VALIDATION_FAILED`（缺原因）、`404`。

#### POST /disputes/{id}/resolve（#20，R4）

请求体：`{ "resolution": "MAINTAIN | REJECT_ALL | APPROVE_ONE", "claimId"?, "conclusion" }`。

| resolution | 争议记录 | 申请与物品 | 成功响应 |
|---|---|---|---|
| `MAINTAIN`（证据不足、复核维持） | **仍为 `OPEN`**（记录维持说明，追加经手/审计） | 申请不变；物品保持 `DISPUTED`，继续冻结交付 | `200 { disputeId, status: "OPEN", resolution: "MAINTAIN" }` |
| `REJECT_ALL` | `RESOLVED` | 相关申请 `REJECTED`；物品回 `IN_STORAGE`（可重新受理） | `200 { disputeId, status: "RESOLVED", resolution: "REJECT_ALL" }` |
| `APPROVE_ONE` | `RESOLVED` | 指定申请 `APPROVED`；物品回 `IN_STORAGE`（可交付） | `200 { disputeId, status: "RESOLVED", resolution: "APPROVE_ONE", claimId }` |

- 三种结果都写 `CustodyEvent(争议裁定/维持)` 与 `AuditLog`；仅在通知功能已启用时通知相关申请人，**通知失败不回滚裁定**，也不作为接口错误返回。
- 错误：`403 SELF_REVIEW_FORBIDDEN`（裁定人涉及本人申请）、`409 ALREADY_RESOLVED`、`422 VALIDATION_FAILED`、`404`。
- **不返回 `422 RULE_DISABLED`**：通知开关只影响是否发送通知，不影响裁定。

#### POST /dispositions/{id}/approve（#29，R4）

请求体 `{ "decision": "APPROVE | REJECT", "reason" }`。
- 成功 `200 { dispositionId, status: "DISPOSED | REJECTED", approver, processedAt }`，`APPROVE` 时物品置 `DISPOSED` 并写经手+审计；
- `403 SELF_APPROVAL_FORBIDDEN`（审批人 = 发起人）；`409 ALREADY_PROCESSED`；`422 RULE_NOT_CONFIGURED`；`403`。
- 发起入口见 #28：`POST /custody-records/{id}/dispositions`（R3），需 `features.disposition.enabled=true` 且保管期限规则已配置；`422 RULE_NOT_CONFIGURED`、`409 BLOCKED_BY_DISPUTE`、`409 BLOCKED_BY_APPLICATION`、`409 ALREADY_DISPOSED`、`403 OUT_OF_SCOPE`。

### 3.7 认领申请与审核

#### POST /custody-records/{id}/claims（#22，R2）

需 `features.claims.enabled=true`；请求体 `{ "ownershipDescription", "evidences": [ { "type", "description", "fileId" } ] }`。
成功 `201 { claimId, status: "PENDING", applicationNo }`。
错误：`422 RULE_DISABLED`（在线认领未启用 → 提示现场办理）；`409 DUPLICATE_IN_PROGRESS`；`409 NOT_CLAIMABLE`（已交付/争议/已处置）；`422 VALIDATION_FAILED`。

#### GET /claims/{id}（#23）

本人读：`{ claimId, applicationNo, status, submittedAt, evidences, timeline, nextStep, version }`；他人 `404`。`version` 用于审核并发控制。
申请状态：`PENDING / NEED_MORE / APPROVED / REJECTED / EXPIRED`；`已领取` 由交付事实派生展示，不新增申请状态。

#### GET /claims（#24）

| 调用方 | 参数 | 返回 |
|---|---|---|
| R2 | `mine=true`（默认） | 仅本人申请：`[{ claimId, applicationNo, status, submittedAt, updatedAt, version }]` |
| R3（本点）/ R4 | `status=PENDING`（或 `NEED_MORE/APPROVED/REJECTED`）+ 可选 `custodyRecordId` | 待审/已审申请列表：`[{ claimId, applicationNo, custodyRecordId, applicantMasked, status, submittedAt, version }]`，**不含**证据内容 |
| 其他组合 | 无权限 | `403 FORBIDDEN` |

> 补 R3/R4 的待审列表，解决「审核入口缺失」（Review #6）。列表不返回证据文件，证据需另经 #27（逐次审计）。

#### POST /claims/{id}/evidences（#25，R2 本人）

请求体 `{ "description"?, "files": [ { "fileId", "type" } ] }`；仅 `NEED_MORE` 可提交；成功 `200 { claimId, status: "PENDING", evidenceCount }`；状态不对 `409 INVALID_TRANSITION`；他人 `404`。
**次数与失效**：仅在补证期限/次数规则**获批并配置**时才限制（如拟议 3 次/7 天，见 TBC-06）；未获批准配置时**不限次、不自动失效**，状态保持 `NEED_MORE`（Review #11、AC-19-3）。

#### POST /claims/{id}/review（#26，R3）

请求体 `{ "decision": "APPROVE | REJECT | NEED_MORE", "reason": "…", "version": <int> }`。`version` **必填**，取审核页打开时读取的 `ClaimDetail.version`；与当前版本不一致返回 `409 VERSION_CONFLICT` 且不新增 `ClaimReview`。补证或状态变化后 `version` 递增，旧审核页必须重新读取后再提交。

- 自审：审核人 = 申请人 → `403 SELF_REVIEW_FORBIDDEN`（BR-10-4）；
- **三种决定都**创建 `ClaimReview`（决定、理由、审核人、时间），并更新 `ClaimApplication.status`；
- `APPROVE` → `APPROVED`；`REJECT` → `REJECTED`；`NEED_MORE` → `NEED_MORE`；
- 成功 `200 { claimId, status, reviewId }`；写审计；
- 错误：`409 REVIEW_DECIDED`、`409 VERSION_CONFLICT`（`version` 与当前版本不一致，不新增 `ClaimReview`）、`403 FORBIDDEN`、`422 VALIDATION_FAILED`（缺理由或 version 缺失）、`404`。

#### GET /claims/{id}/evidences（#27，R3/R4）

返回**材料元数据清单，不返回直链或签名 URL**：

```json
{ "claimId": "…", "items": [ { "evidenceId": "…", "type": "照片", "description": "…", "submittedAt": "…", "fileId": "…" } ] }
```

- 访问材料本体走 **#46 `GET /files/{fileId}/content`**：每次请求（含重复/Range）重新鉴权并写 `AuditLog`，审计成功后才返回内容；审计失败 `503 AUDIT_FAILED`、`data=null`。
- 本接口自身**先写一条「材料清单查看」审计**再返回元数据；失败同样 503。
- 越权 `403`；跨点 `403 OUT_OF_SCOPE`；申请不存在 `404`。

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
| 未入库/已处置 | `409 INVALID_STATE` / `409 ALREADY_DISPOSED` |
| 未核验 | `422 NOT_VERIFIED` |
| 无权限/跨点 | `403 FORBIDDEN` / `403 OUT_OF_SCOPE` |
| 审计失败 | `503 AUDIT_FAILED`（不写交付） |

### 3.9 通知

#### GET /notifications（#30，R2 本人）

参数 `unreadOnly=true`、`page/pageSize`；返回 `{ items: [ { notificationId, eventType, channel, deliveryStatus, readAt, createdAt, title, body, link } ], unreadCount }`。
`features.notifications.inApp=false` 时返回空集（不报错）。

#### POST /notifications/{id}/read（#31）

本人标记已读；`200 { readAt }`；他人 `404`。

#### PUT /me/notification-preferences（#32，R2）

请求体 `{ "channels": { "inApp": true, "email": false, "sms": false } }`；未经用户同意不得外发；`features.notifications.external=false` → `422 RULE_DISABLED`（TBC-04）。
**记录粒度**（X12 候选）：同一事件按「接收人 + 渠道」各自建记录，可分别重试与记回执；与 D11 单条记录逐渠道更新的画法差异保留为 X12 待裁决，接口字段按分记录预留（`channel` + `deliveryStatus` 每条记录一组）。

### 3.10 治理（举报与管理员直接核查）

#### POST /reports（#33，R2/R3；`features.reports.enabled=true`）

请求体 `{ "targetType": "LOST_POST | FOUND_POST", "targetId", "type": "FAKE | PRIVACY | HARASSMENT | OTHER", "description" }`。
- 目标已下架/不存在 → `404 NOT_FOUND`；
- 同用户重复举报 → `200 { reportId, merged: true, count }`（合并计数，不新增单）；
- 成功 `201 { reportId, status: "PENDING" }`；限流 `429`；
- 举报人身份对外不可见。

#### POST /reports/{id}/resolve（#35，R4）

请求体 `{ "decision": "TAKE_DOWN | REJECT", "reason": "…" }`；`TAKE_DOWN` 时写 `FoundItemPost/LostItemPost.status = TAKEN_DOWN` 与 `AuditLog`，保留原内容与处理历史；重复决定 `409 ALREADY_PROCESSED`；无权 `403`。

#### POST /admin/contents/{type}/{id}/takedown（#37，R4）

**管理员直接核查/下架的入口**，用于巡查发现的问题，**不生成 `ContentReport`、不伪造举报单**（设计输入 §2、§3）。
请求体 `{ "reason": "…", "source": "PATROL | REPORT_REVIEW | OTHER", "reportId"? }`。
- 成功 `200 { targetType, targetId, status: "TAKEN_DOWN", moderationId, takenDownAt, previousStatus }`；`previousStatus` 为下架前状态（ER `previous_status`），供恢复使用；
- 写 `AuditLog`（处理人、时间、理由、前后可见性）与治理记录（`moderationId`，不写 `reporter` 字段）；若来自举报则 `reportId` 关联并同时更新举报结果；
- 重复下架幂等；目标不存在 `404`；`400`（`type` 非法）。

#### POST /admin/contents/{type}/{id}/restore（#36，R4）

请求体 `{ "reason" }`；恢复按 `previousStatus` 回下架前状态（S03 P5）；成功 `200 { targetType, targetId, status: "RESTORED", moderationId, restoredAt, previousStatus }`；无保存依据时 `422 RESTORE_STATE_UNKNOWN`；写审计。

### 3.11 暂存点维护与核实

| 端点 | 角色 | 说明 |
|---|---|---|
| `GET /admin/storage-locations`（#41） | R4 | 全量列表（含待核实/不接收暂存备注），可筛选 `verified` |
| `POST /storage-locations`（#42） | **R3 本点 / R4** | 新增：`{ name, address, serviceHours?, acceptsStorage, contacts? }`，首次录入 `verificationStatus=PENDING`；**不能自标已核实**、不能越点 |
| `PUT /storage-locations/{id}`（#43） | **R3 本点 / R4** | 编辑名称、地点、服务时段、接收范围；越点 `403 OUT_OF_SCOPE`；不能改 `verificationStatus`（该字段只能由 #44 改） |
| `POST /admin/storage-locations/{id}/verify`（#44） | **仅 R4** | 核对资格与服务信息后置 `VERIFIED`；`403` 给非 R4（含 R3 自行核实）；写审计 |

> 已核实且 `acceptsStorage=true` 的点位才进入 #6 的移交候选；`verified=false` 的点位须显示「待核实」。**核实状态不能被维护接口修改**（BR-05-1、AC-05-1～3、设计输入 §4 UC-05）。

### 3.12 文件与材料

| 端点 | 权限 | 说明 |
|---|---|---|
| `POST /files`（#45） | R2/R3/R4 | `multipart`：`file`、`purpose`（`PUBLIC_IMAGE` / `EVIDENCE`）。返回 `{ fileId, purpose, fileStatus }`（上传后 `fileStatus=ACTIVE`）；`EVIDENCE` 进私有桶；`PUBLIC_IMAGE` 需属主，公开前仅本人/工作人员可见 |
| `GET /files/{id}/content`（#46） | 公开帖子配图：R1；线索图片：沿用 #11，未授权返回 404；材料：R3/R4 且**逐次**鉴权+审计 | 服务端代理预览/下载（`disposition=inline` 或 `attachment`，支持 `Range` 续传）。**每次请求重新鉴权并先写审计，成功后才读取私有桶返回内容**；失败 `503 AUDIT_FAILED` 不返回内容；不签发独立可用的存储 URL；材料响应 `Cache-Control: no-store`；文件已软删（`fileStatus=DELETED`）时不可再取内容（404） |
| `DELETE /files/{id}`（#47） | 本人（未关联文件） | 仅本人可删。未引用时设置 `fileStatus=DELETED` 和 `deleted_at`，返回 `204` 无响应体。已被帖子、线索或证据引用返回 `409 FILE_IN_USE` |

### 3.13 管理与审计

- `GET /admin/users`（#38）：R4，`keyword/page`；返回脱敏账号列表（含 `displayName`，可为空，TBC-01）。
- `GET /admin/audit-logs`（#40）：R4，参数 `action、targetType、actor、from、to、page`；**只读**；返回 `[{ logId, actor, action, targetId, result, occurredAt, detail? }]`，角色变更的 `detail` 含变更前后角色与理由。

---

## 4 关键语义与错误码对照（供评审）

| 业务动作 | 允许 | 拒绝 | 留痕 |
|---|---|---|---|
| 登记 | R3 本点；`Idempotency-Key`；唯一编号 | 非本点 `403`；重试耗尽 `409 NUMBER_RETRY_EXHAUSTED`；未配置字段 `422` | `CustodyRecord` + `CustodyEvent` + `AuditLog` |
| 审核 | R3；非自审；请求必带读取时的 version；三决定均创建 `ClaimReview` | 自审 `403`；无理由 `422`；重复 `409 REVIEW_DECIDED`；版本不符 `409 VERSION_CONFLICT` | `ClaimReview` + `AuditLog` |
| 交付 | R3 本点；守卫 5 条 | `409 ALREADY_CLAIMED / HANDOVER_CONFLICT / BLOCKED_BY_DISPUTE / BLOCKED_BY_APPLICATION` | `HandoverRecord` + `CustodyEvent` + `AuditLog` |
| 争议 | R3 发起；R4 裁定，`MAINTAIN` 保持 `OPEN` | 利益冲突 `403`；重复裁定 `409 ALREADY_RESOLVED` | `ClaimDispute` + `CustodyEvent` + `AuditLog` |
| 处置 | R3 发起、R4 审批（异人）；规则已配置 | 同人 `403 SELF_APPROVAL_FORBIDDEN`；规则未配置 `422`；阻塞 `409` | `ItemDispositionRecord` + 审计 |
| 通知 | 事件 + 接收人 + 渠道分别记录；授权后外发 | 未授权 `422 RULE_DISABLED`；失败不回滚业务 | `Notification` |
| 治理 | R4 直接核查/下架（#37）或举报处置（#35）；恢复（#36） | 无权 `403`；已下架不可举报 `404`；重复合并 | 治理记录 + `AuditLog`，不伪造举报单 |
| 材料访问 | 服务端代理（#46）逐次鉴权+审计 | 越权 `403`；审计失败 `503` 不返回内容 | 每次请求一条 `AuditLog` |

**第二次交付为什么被拒绝**：`HandoverRecord` 对 `CustodyRecord` 最多一条有效交付（类图 1–0..1），`POST /handover` 先按登记行锁读取状态；已 `CLAIMED` 返回 `409 ALREADY_CLAIMED`，并发情况下唯一约束/版本条件拦截，返回 `409 HANDOVER_CONFLICT`，原交付记录与时间不变。

---

## 5 与需求的追溯

| FR | 端点 | AC 关键点 |
|---|---|---|
| FR-01/16 | #8、#9 | 必填校验、遮蔽、非本人 403 |
| FR-02/03 | #4、#5 | 白名单字段、过滤已下架/已处置/非公开字段、未接收不展示地点 |
| FR-04 | #12 | 公开/私有字段分离 |
| FR-05 | #6、#41–#44 | 已核实点位、待核实提示、R3 本点维护、仅 R4 核实 |
| FR-06 | #13 | 本人回执查询、通知失败不影响 |
| FR-07/08/21 | #14–#17 | 编号唯一、重试、库存本点、时间线 |
| FR-09 | #7 | 证明类型清单、隐私提示 |
| FR-10/12/23 | #22–#27、#38–#40、#46 | 逐次审计代理、自审 403、白名单、鉴权矩阵 |
| FR-11 | #21 | 守卫五条、409、唯一交付 |
| FR-13/25 | #30–#32 | 站内/外部分渠道、开关、失败隔离 |
| FR-14/15 | #18–#20、#28–#29 | 异人裁定/审批、`MAINTAIN` 保持 OPEN、规则未配置拒绝 |
| FR-17 | #10、#11 | 线索仅寻找中可提交、敏感拦截 |
| FR-18–20 | #22–#25 | 开关默认关、补证、本人隔离、R3/R4 待审列表 |
| FR-22 | #33–#37 | 重复合并、下架留痕、直接核查不伪造举报单、按 `previousStatus` 恢复 |
| FR-24 | — | 复用 #4/#5 等业务接口，另测时延/易用（无独立接口） |

---

## 6 与设计输入的一致性检查

| 设计输入要求 | 本文对应 | 状态 |
|---|---|---|
| 拒绝第二次交付 | #21 `409 ALREADY_CLAIMED` + 唯一约束 | ✅ |
| 守卫含争议与阻塞申请 | #21 守卫 3/4 | ✅（阻塞集合 X08 待定，错误分支已留） |
| 材料服务端代理、逐次鉴权审计、禁旧链接 | §1.6、#27、#46、§3.8 审计说明 | ✅（重复访问两次两条审计；撤权后拒绝） |
| 公开图片与证明材料分开 | §1.6 `PUBLIC_IMAGE` vs `EVIDENCE` | ✅ |
| 登记换号不重复落库 | #14 `Idempotency-Key` + 服务端重试 | ✅（耗尽 409） |
| 权限为角色+本人+本点+状态 | §1.2、§2；#6 R2+；#42/#43 R3 本点/R4；#44 仅 R4 | ✅ |
| 通知分渠道独立记录 | §1.3/§3.9（X12 候选；与 D11 差异保留） | ⚠ X12 待裁决 |
| 未核实点位不承诺服务 | #6 `verified=false` + `hint` | ✅ |
| 现场无申请核验 | #21 `claimId:null` + `verificationMethod` | ⚠ 关联结构 X06 待定 |
| 处置规则未配置不处置 | #28 `422 RULE_NOT_CONFIGURED` | ✅ |
| 巡查不伪造举报单 | #37 管理员直接核查/下架，不建 `ContentReport` | ✅ |
| 开放问题不写死 | §1.7 开关、§6 待决 | ✅ |

---

## 7 正式契约文件与校验

| 文件 | 作用 | 状态 |
|---|---|---|
| [docs/design/api/openapi.yaml](api/openapi.yaml) | OpenAPI 3.0.3 机器可读契约（48 个操作、43 条路径、151 个 Schema） | 正式契约（待评审） |
| [docs/design/api/openapi.json](api/openapi.json) | 同内容 JSON（工具链与校验使用） | 正式契约（待评审） |
| [docs/design/api/README.md](api/README.md) | 契约查看方式、权限/错误/变更约定 | 说明 |

**契约覆盖（v1.3 候选稿自检，2027-01-01）**：

- 48 个操作与 §2 端点总表 48 行一一对应；operationId 唯一；
- 所有 `$ref` 可解析；路径参数均已声明；YAML 与 JSON 解析等价（自检脚本逐项比对）；
- 安全方案：同源 Cookie（`JSESSIONID`）；所有非 GET 操作声明 `X-CSRF-TOKEN`；§1.4 所列写操作声明 `Idempotency-Key`；
- 权限：每个操作同时给出 `x-required-roles` 与说明；公开接口显式 `security: []`，`/files/{id}/content` 允许匿名或会话（按文件用途判定）；
- 错误：统一 `ErrorResponse`（`code`/`message`/`traceId`/`errors`），错误码清单见 §1.3；
- 与相关文档：字段与英文枚举对齐 [ER 设计](er-design.md) 与 §1.8；模块、事务、材料代理与审计顺序对齐 [架构设计](architecture-design.md) 与 [ADR-0001](adr/0001-modular-monolith.md)；需求编号沿用 SRS/矩阵 v1。
- 未决项（X06 现场核验关联、X08 阻塞申请集合、X12 通知记录粒度、TBC-01/02/03/04/06/08/11/12）在契约中以描述、可选字段与通用错误保留，未写成硬约束。

## 8 后续步骤

1. 本文与 OpenAPI 交团队评审并签字；评审通过后由 springdoc 生成结果与契约对照，差异走变更流程并更新本文件与 OpenAPI；
2. 与 ER 设计联调：确认字段与 `fileId`、`storagePlace`、`acceptsStorage`、`display_name` 等一致（本轮已按 ER v0.1 核对）；
3. 与架构设计对齐模块与事务边界（材料服务端代理、交付事务、审计顺序）；
4. 待 X06/X08/X12 等裁决后，回填 `claimId` 可空、阻塞申请集合与通知记录粒度，并同步 OpenAPI；
5. 按迭代计划开发前准备，编写首批验收用例（M1-T01～M1-T06 及后续增量）并回填测试编号（TC-<FR>-<序号>）。
