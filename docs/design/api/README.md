# API 正式契约（docs/design/api）

第 15 周 · 2026-12-22 · 负责人：孟圣雨（API 接口设计）

本目录是 API 接口的**正式契约**。设计理由与统一约定见 [API 接口设计与正式契约](../api-design.md)（v1.3 候选稿，基于 v1.2）；逐端点的字段、必填、类型、响应结构与权限以本目录的 OpenAPI 文件为准。

## 1. 文件

| 文件 | 说明 |
|---|---|
| [`openapi.yaml`](openapi.yaml) | OpenAPI 3.0.3 契约（48 个操作、43 条路径、151 个 Schema），推荐阅读/引用 |
| [`openapi.json`](openapi.json) | 同一份契约的 JSON 形式，供工具链与脚本校验 |
| [`../api-design.md`](../api-design.md) | 设计说明、统一约定、错误码清单（§1.3）、幂等/并发与关键业务语义（§1.4、§4）、与 ER/架构的一致性检查（§6） |

两份 OpenAPI 文件必须保持等价；修改任一份时同步另一份，并按下面第 6 节校验。

## 2. 查看与使用

- Swagger Editor：打开 <https://editor.swagger.io/>，导入 `openapi.yaml`；
- VS Code：安装 OpenAPI (Swagger) Editor 插件后右键预览；
- 后端落地：Spring Boot 使用 springdoc，将生成的 `/v3/api-docs` 与本契约逐项对照，发现差异走变更流程；
- 前端/测试：按本契约的路径、字段、错误码编写 API 客户端与验收用例。

## 3. 统一约定

- **基础路径**：`/api/v1`（`servers` 已声明）；JSON（UTF-8）；时间 ISO 8601。
- **统一响应**：`{ "code": "OK", "message": "…", "data": …, "traceId": "…" }`；错误使用 `ErrorResponse`（`code`/`message`/`traceId`/`errors`）。
- **认证**：同源 Cookie 会话（`JSESSIONID`，Secure、HttpOnly）；`securitySchemes.cookieAuth`。
- **CSRF**：除 GET 外的操作全部声明请求头 `X-CSRF-TOKEN`。
- **幂等**：`POST /custody-records`、`POST /custody-records/{id}/handover`、`POST /claims/{id}/review`、`POST /disputes/{id}/resolve`、`POST /dispositions/{id}/approve`、`POST /reports/{id}/resolve` 声明 `Idempotency-Key`。
- **分页**：`page`（默认 1）、`pageSize`（默认 20，≤100）；响应 `{ items, page, pageSize, total }`。
- **权限**：每个操作同时标注 `x-required-roles` 与中文说明；公开接口 `security: []`，`/files/{id}/content` 允许匿名或会话，按文件用途判定。
- **错误**：HTTP 状态 + 业务 code 双层表达；422 返回字段级 `errors`；409 表示状态/并发冲突；503 表示审计或外部依赖失败；完整业务码清单见 [api-design.md §1.3](../api-design.md#13-统一错误模型)。
- **枚举**：英文枚举以 [api-design.md §1.8](../api-design.md#18-枚举取值约定与-er--建模约定统一) 与 ER 设计为准（`SearchStatus`、`PublicationStatus`、`CustodyStatus`、`ClaimStatus`、`DisputeStatus`、`StorageVerificationStatus`、`FilePurpose`、`FileStatus`、`ItemTipStatus` 等）；`AccountStatus` 取值待 TBD，API 暂为 string。
- **字段映射**：ER `display_name` ↔ API `displayName`（登录/当前会话必填，值可为 null）；`previous_status` ↔ 管理响应 `previousStatus`；`file_object.status` ↔ 上传响应 `fileStatus`（软删后 `DELETED`）。
- **并发**：`ClaimDetail.version` 供审核并发控制；审核请求**必填**读取时的 `version`，不一致 `409 VERSION_CONFLICT` 且不新增审核记录；补证后版本递增。

## 4. 业务域与端点

13 个标签：认证与账户、公开查询、寻物信息、招领与回执、暂存与经手、认领申请与审核、交付、争议与处置、通知、治理、暂存点维护、文件与材料、管理与审计。

重点边界（必须保持）：

- 交付守卫 5 条：`IN_STORAGE`、核验通过、无未结争议、无其他阻塞申请、`secondConfirm=true`；第二次交付 `409 ALREADY_CLAIMED`，并发 `409 HANDOVER_CONFLICT`，原记录不变；
- 登记编号冲突由服务端重试（≤3 次拟议），耗尽 `409 NUMBER_RETRY_EXHAUSTED`，不落库、不发成功回执；
- 争议 `MAINTAIN` 保持 `OPEN`，`REJECT_ALL/APPROVE_ONE` 才 `RESOLVED`；`APPROVE_ONE` 必填 `claimId`；
- 审核人不得自审（`403 SELF_REVIEW_FORBIDDEN`），三种决定都创建 `ClaimReview`；审批人不得与发起人相同；
- 证明材料只能经服务端代理 `GET /files/{id}/content` 读取，每次请求（含重复、Range 续传）重新鉴权并先写审计，审计失败 `503 AUDIT_FAILED` 且不返回内容；文件软删（`fileStatus=DELETED`）后不可再取内容；
- 争议锁定不因在线认领/通知开关关闭而放行；
- 管理员直接下架（`POST /admin/contents/{type}/{id}/takedown`）不依赖举报单、不伪造 `ContentReport`。

## 5. 未决项（契约中保留、不写死）

| 编号 | 待决问题 | 契约中的处理 |
|---|---|---|
| X06 | 现场核验无线上申请时，核验记录/证据与登记的关联 | `claimId` 可空；无申请现场核验按 `verificationMethod` + 服务端核验记录 |
| X08 | 「其他阻塞申请」的分类 | `409 BLOCKED_BY_APPLICATION` 已定义，集合待裁决 |
| X12 | 通知记录粒度（事件/接收人/渠道） | 按渠道分记录预留（`channel` + `deliveryStatus` 每条记录一组） |
| TBC-08 | 寻物结束后是否重开 | 操作 9 禁止重开，操作 48 保留本人的结束记录，详见[本人维护](../api-design.md#my-lost-posts) |
| TBC-01/02/03/04/06/11/12 | 认证来源、发布资格、处置期限、通知开关、在线认领、举报范围、点位联系方式 | 以功能开关、默认关闭与可选字段保留；未批准不启用 |

## 6. 校验与变更

提交前至少完成：

1. `openapi.yaml` 可被 Swagger Editor/OpenAPI 工具解析，且与 `openapi.json` 语义等价；
2. 48 个操作与 [api-design.md §2](../api-design.md#2-端点总表) 的 48 行逐条对应，`operationId` 唯一；
3. 所有 `$ref` 可解析、路径参数齐全、每个操作有 2xx 响应；
4. 非 GET 操作均带 `X-CSRF-TOKEN`；幂等操作均带 `Idempotency-Key`；
5. 权限与错误码与 api-design.md §1.2、§1.3 及 ER/架构设计一致。

**变更流程**：需求/ER/架构变化影响字段或错误码时，先改 `api-design.md` 与（或）相关模型，再同步 OpenAPI 两份文件，提 PR 由非作者评审；已进入开发的字段变更需记录到需求追溯矩阵与变更记录。评审签字后 v1.2 生效；后续版本按 v1.x 迭代。

## 7. 来源

- SRS v3.0、需求分析规约与追溯矩阵 v1、设计输入 v0.1、技术选型；
- [架构设计](../architecture-design.md)、[ADR-0001](../adr/0001-modular-monolith.md)、[ER 设计](../er-design.md)；
- API 设计 v0.2（PR #65，宋新悦 review 通过并合并）、v1.0 修订（Issue #74，PR #77）、v1.1 字段/枚举对齐修订与 v1.2 复审阻塞项修正（宋新悦二轮 Review 后续）。
