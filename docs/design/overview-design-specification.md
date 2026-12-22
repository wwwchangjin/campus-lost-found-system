# 校园失物招领与暂存认领系统 概要设计规约

| 项目 | 内容 |
| --- | --- |
| 文档编号 | HLD-CLF-2026 |
| 文档版本 | v0.1（团队评审通过稿） |
| 编制日期 | 2026-12-22 |
| 编制与整合 | 王长今 |
| 专项设计 | 徐千顺（架构与 ADR）、宋新悦（数据库与 ER）、孟圣雨（API） |
| 建议入库路径 | `docs/design/overview-design-specification.md` |
| 来源基线 | [main@048e260f](https://github.com/wwwchangjin/campus-lost-found-system/tree/048e260f86232b6ae2545c4c89d59875c694f6c7)（同步 #73、#77、#78） |
| 文档状态 | 2026-12-22 原稿团队评审通过；PR #76 修订待复审；待课堂评审，正式定稿后升级为 v2.0 |

> 来源内容以所列 main 提交为基线；本文相对链接按 2026-12-22 的新分类目录调整；同期合并后的同步修订待 PR #76 复审。

## 1. 目的与设计范围

本规约将架构、数据库和接口三个专项设计整合为统一的开发依据，明确模块职责、数据归属、接口边界、跨模块操作及其约束。详细字段、枚举、图源及端点定义由各专项文档维护，本规约保留共同设计口径与一致性验收依据。

以 [SRS v3.0](../requirements/srs-v3.0.md)、[需求分析规约](../requirements/requirements-analysis-specification.md)、[需求追溯矩阵 v1](../requirements/traceability-matrix-v1.md)、[设计输入 v0.1](design-input-v0.1.md)及[模型一致性记录](../reviews/model-consistency.md)为依据。需求分析规约已随 [PR #70](https://github.com/wwwchangjin/campus-lost-found-system/pull/70) 入库并定稿；正式需求基线、教师签字及部分模型附件的凭证仍应按 [Issue #62](https://github.com/wwwchangjin/campus-lost-found-system/issues/62) 核实。本文不变更既有需求编号、优先级与验收条文。

核心目标是贯通信息发布与检索、真实暂存登记、归属核验、实物交付及经手追踪，同时保护证明材料和个人信息。在线认领、消息通知、完整争议复核、长期无人认领处置及候选举报入口按已有需求范围、开关与裁决进度实施，不因设计预留而视为本期必做。预设核心走查：关闭在线申请和通知，现场登记无招领帖的物品，再由工作人员核验并完成一次有效交付。

| 角色 | 系统职责与访问边界 |
| --- | --- |
| R1 访客 | 浏览公开信息与归属证明指引；不能访问内部库存和材料 |
| R2 师生 | 发布与维护本人信息、提供线索、查询本人移交；在线申请仅在获批启用后提供 |
| R3 暂存点工作人员 | 在授权点位办理登记、库存、现场核验与交付；不得自行核实点位或自审 |
| R4 管理员 | 角色管理、点位核实、信息治理、异常裁定及授权范围内只读审计；不代替 R3 完成实物交付 |

## 2. 总体架构设计

### 2.1 架构风格与部署边界

系统采用前后端分离、同源 HTTPS 部署的模块化单体。浏览器统一访问 Nginx，前端为 Vue 静态页面，后端为单一 Spring Boot 服务，按业务能力划分模块；模块间通过应用接口协作，关键交付写操作在同一 PostgreSQL 事务内完成。数据库与私有对象存储不直接暴露给浏览器。外部身份与消息服务通过适配器接入。

![系统总体架构图（徐千顺，PR #73）](../../models/architecture/system-architecture.svg)

图源：[Draw.io 可编辑文件](../../models/architecture/system-architecture.drawio)（[固定版本在线预览](https://github.com/wwwchangjin/campus-lost-found-system/blob/048e260f86232b6ae2545c4c89d59875c694f6c7/models/system-architecture.svg)） ｜ [架构设计说明](architecture-design.md) ｜ [架构 PR #73](https://github.com/wwwchangjin/campus-lost-found-system/pull/73)。

| 层次 | 现有设计技术与约束 |
| --- | --- |
| 前端 | Vue 3、TypeScript、Vite、Element Plus；兼容移动浏览器 |
| 接入 | Nginx、HTTPS、前端与 /api/v1 同源；Cookie 会话、CSRF |
| 后端 | Java 21、Spring Boot 4.2、Maven、Spring MVC、Spring Security、Spring JDBC |
| 数据 | PostgreSQL + Flyway；架构/ADR 写 PostgreSQL 17，ER 文档写 16，需统一实际目标版本（HLD-01） |
| 文件存储 | S3 兼容私有存储；ADR 计划以 SeaweedFS 单节点演示，数据库保存元数据及引用 |
| 契约与运维 | REST、OpenAPI 3、springdoc 3.3，Docker Compose、持久化卷、GitHub Actions、JUnit、Testcontainers；初始化时核对组件兼容性与具体版本 |

### 2.2 模块划分、数据归属与协作接口

| 模块 | 核心职责 | 主要数据 | 外部协作边界 |
| --- | --- | --- | --- |
| 账户、授权与审计 | 身份、角色、数据范围授权及追加式审计 | user_account、role、user_account_role、role_permission、audit_log | 供其他模块完成当前权限校验及审计写入 |
| 寻物、招领与查询 | 寻物/招领信息、线索、维护及公开投影 | lost_item_post、found_item_post、item_tip、post_image（关联） | 通过暂存模块获取可公开的保管事实；发布不生成库存 |
| 暂存与现场认领 | 暂存点、接收、库存、核验、交付及相关争议/处置 | storage_location、custody_record、custody_event、claim_application、ownership_evidence、claim_review、handover_record、claim_dispute、claim_dispute_claim、item_disposition_record | 统一写入实物状态及归属证据关联（#27）；接收必要审计及授权结果，通知在提交后处理 |
| 证明材料 | 上传、用途、属主、元数据及应用代理读取 | file_object（核验关联由暂存模块负责写入） | 原件走 #46；不向浏览器暴露私有存储；逐次鉴权和审计 |
| 信息治理 | 核查、下架、恢复与历史 | content_report、moderation_record | 调用信息模块变更可见性，不伪造举报单，不改变实物状态 |
| 通知 | 获批渠道的事件投递、状态及重试 | notification、notification_outbox（候选） | 根据已提交的业务事实异步投递，失败不回滚交付 |

幂等记录 idempotency_key 为跨写操作的基础设施，由操作所属模块与事务共同管理，避免重复生成业务事实。共享数据库不意味着任意模块可以直接修改其他模块的主责数据；具体构件接口在详细设计中定义。

### 2.3 架构决策（ADR-0001）

详见 [ADR-0001：采用同源部署的模块化单体](adr/0001-modular-monolith.md)。选择该形态主要考虑四人团队的开发联调成本，以及暂存、核验、交付对同一数据库事务的依赖；未采用微服务，以避免分布式事务和多服务运维开销。相比普通分层单体，按业务模块集中状态与规则更便于维护。代价是模块统一发布和单机故障影响整体服务，需用测试、备份及恢复验证控制风险。

对象存储按 ADR 使用 S3 兼容 SeaweedFS 演示方案，取代设计输入中的早期 MinIO 选型建议；归属证明仍由应用代理访问。恢复验收须证明数据库与对象存储成对恢复后，原引用仍可经授权读取并写入审计，撤权或审计失败时不得返回材料。

ADR 已记录 2026-12-17 经 #67 批准的六项决定为 Accepted。#73 已合并架构 v0.2 与评审修订，但其四项补充提案（含幂等恢复、投递待办等）仍按 ADR 联审，不因合并自动标为 Accepted；课堂签字另行登记。

## 3. 数据库与 ER 设计

### 3.1 ER 图

**ER 原图：** [models/data/er-diagram.mmd](../../models/data/er-diagram.mmd)，以 [数据库设计说明](er-design.md) 为字段及约束的解释来源（[PR #69](https://github.com/wwwchangjin/campus-lost-found-system/pull/69) 已经组内批准合并）。本版 ER 经评审修订后包含 25 张表、36 条图示关系，覆盖 E-01～E-17，并补充 8 张关联或基础设施表。附录 A 为来源基线的原图展示，不另行定义数据模型。

### 3.2 数据域与表清单

| 数据域 | 表名 | 主要作用 |
| --- | --- | --- |
| 账户授权 | user_account、role、user_account_role、role_permission | 一个校园身份对应一个账户；角色授权、权限及历史 |
| 信息发布及线索 | lost_item_post、found_item_post、item_tip、post_image | 发布人、公开描述、私有特征、可见性、线索及配图 |
| 暂存与经手 | storage_location、custody_record、custody_event | 真实接收、唯一编号、库存状态、库位与追加式经手 |
| 核验认领与交付 | claim_application、ownership_evidence、claim_review、handover_record | 申请、证明、审核决定与唯一实物交付；保留无申请路径 |
| 争议与处置 | claim_dispute、claim_dispute_claim、item_disposition_record | 争议及涉及申请、裁定依据和处置记录 |
| 文件 | file_object | 文件用途、属主、存储 key、状态等元数据；二进制在对象存储 |
| 治理与审计 | content_report、moderation_record、audit_log | 举报、管理员独立核查、恢复及不可覆盖的审计事实 |
| 重试通知 | idempotency_key、notification、notification_outbox | 防止重复写入、分渠道通知；outbox 为待确认候选 |

### 3.3 关键关系、约束及状态

| 对象 | 关系与约束 | 设计目的 |
| --- | --- | --- |
| 招领帖与暂存登记 | custody_record.found_item_post_id 可空且唯一；点位外键必填；registration_no 唯一、不可改、不可复用 | 允许无招领帖登记；发布不能等同接收 |
| 认领申请 | 每份申请指向一份登记；(custody_record_id, applicant_id) 在 PENDING/NEED_MORE 上建立部分唯一索引（范围待核） | 同一人对同一物品至多一份进行中申请 |
| 归属证据 | claim_application_id、custody_record_id 至少一项非空；file_id 可空并引用 file_object | 文字材料与文件材料均可记录；现场核验的最终审核关系仍待 X06 |
| 交付记录 | custody_record_id 非空且 UNIQUE；claim_application_id 可空且唯一 | 每份暂存登记至多一笔有效交付，现场交付无需伪造申请 |
| 争议涉及申请 | claim_dispute_claim 关联争议与相关申请；争议状态与 resolved_at 一致 | 保留争议范围及裁定依据 |
| 通知记录 | (event_id, recipient_id, channel) 唯一（X12 候选口径） | 区分站内和外部渠道，重试不新建重复事实 |
| 审计及文件 | audit_log、custody_event 追加留痕；人工操作责任人可追溯；文件被引用时拒绝删除 | 保证历史完整性，隔离内部材料及公开图片 |

主键采用 UUID，业务编号独立；时间使用 timestamptz 并统一 UTC 存储。英文枚举以 API §1.8 和 ER §6 的对照为依据。实物状态、寻物进度、招领信息可见性及申请状态独立存储，不按某一状态直接覆盖另一状态。

| 状态对象 | 取值及边界 |
| --- | --- |
| S01 实物状态 | IN_STORAGE、DISPUTED、CLAIMED、DISPOSED；未接收 NOT_RECEIVED 为派生值；已领取和已处置互斥 |
| S02 申请状态 | PENDING、NEED_MORE、APPROVED、REJECTED、EXPIRED；通过不等于实物交付；未批准期限不自动失效 |
| 寻物进度 | SEARCHING、FOUND、CLOSED、TAKEN_DOWN；重新开启、恢复等按确认规则处理 |
| S03 招领可见性 | PUBLISHED、PENDING_VERIFY、TAKEN_DOWN；恢复前核对条件及 previous_status |
| 争议状态 | OPEN、RESOLVED；MAINTAIN 保持 OPEN，交付仍冻结 |

## 4. API 契约设计

### 4.1 接口总体约定

[API 接口设计 v1.0](api-design.md)及 [OpenAPI YAML](api/openapi.yaml) / [JSON](api/openapi.json) 已随 [PR #77](https://github.com/wwwchangjin/campus-lost-found-system/pull/77) 合并，含 47 个操作、43 条路径与 145 个 Schema，仍待正式评审签字。附录 B 为端点索引；逐端点字段、必填、结构与权限以正式契约文件为准，本文不擅改路径、字段、错误码或待决项。

| 类型 | 约定 |
| --- | --- |
| 基础路径及格式 | /api/v1；JSON UTF-8；文件上传 multipart/form-data；文件读取成功返回实际内容 |
| 会话与授权 | 同源 Cookie 会话（Secure、HttpOnly），非 GET 按契约校验 CSRF；角色、本人、本点、对象状态及字段白名单组合授权 |
| 时间与分页 | ISO 8601 带时区；page 默认 1、pageSize 默认 20、最大 100；无匹配返回 200 和空列表 |
| JSON 响应 | code、message、data、traceId；422 字段校验附 errors；错误响应不泄漏内部数据或堆栈 |
| 写操作的重试 | 登记、交付、审核等按 §1.4 使用 Idempotency-Key；同一有效请求重放不生成第二笔业务事实 |
| 敏感资料 | 证明材料每一次预览/下载/Range 请求均重新鉴权，审计成功后才代理返回；Cache-Control: no-store；禁止存储直链 |

### 4.2 核心接口契约摘要

| 编号 / 端点（省略 /api/v1） | 权限、主要输入 | 成功输出 | 代表性拒绝 |
| --- | --- | --- | --- |
| #4 GET /public/items | R1；类别、时间范围、关键词、地点、分页等 | 200 分页公开摘要 | 422 VALIDATION_FAILED；无匹配 200 空列表 |
| #5 GET /public/items/{id} | R1；公开对象 ID | 200 详情及派生 custody 状态；冻结与终态不指引领取 | 不返回库位、私有特征、材料 |
| #6 GET /public/storage-locations | 已登录拾得者；查询可用点位 | items、hint；未核实点位不给移交承诺 | 401；无核实点位提示待核实 |
| #8 POST /lost-posts | R2；category、lostAt、lostLocation、description | 201 id、SEARCHING、publicPreview | 422 VALIDATION_FAILED/SENSITIVE_CONTENT、429 |
| #12 POST /found-posts | R2；category、foundAt、foundLocation、publicDescription，私有特征与配图可选 | 201 id、PUBLISHED、publicPreview | 422 SENSITIVE_CONTENT；发布不创建登记 |
| #14 POST /custody-records | R3 本点；Idempotency-Key、category、receivedAt、storageLocationId；foundPostId 可空 | 201 recordId、registrationNo、IN_STORAGE、receivedAt、storageLocationId | 409 NUMBER_RETRY_EXHAUSTED、403 OUT_OF_SCOPE；审计失败回滚（错误码待 HLD-04 统一） |
| #15～17 库存、登记详情与经手 | R3 本点、R4 授权只读；编号、类别、状态、记录 ID 等 | 授权库存、登记详情、经手时间线 | 403 OUT_OF_SCOPE / FORBIDDEN |
| #22、25、26 线上申请、补证、审核 | 启用后按本人/R3 本点授权；证明文本、引用、决定、理由 | 申请号或审核记录与申请状态 | 422 RULE_DISABLED、409 DUPLICATE_IN_PROGRESS/REVIEW_DECIDED、403 SELF_REVIEW_FORBIDDEN |
| #21 POST /custody-records/{id}/handover | R3 本点；Idempotency-Key、可空 claimId、verificationMethod、recipientChecked、secondConfirm 等 | 201 handoverId、custodyRecordId、CLAIMED、handedOverAt、handedOverBy | 409 ALREADY_CLAIMED/HANDOVER_CONFLICT/BLOCKED_BY_DISPUTE/BLOCKED_BY_APPLICATION、422 NOT_VERIFIED、503 AUDIT_FAILED |
| #45 POST /files | R2/R3/R4；file、purpose | fileId、purpose | 仅保存成功后确认材料上传成功 |
| #46 GET /files/{id}/content | 按用途授权；ID、disposition、可选 Range | 文件内容；证据需逐次审计 | 503 AUDIT_FAILED；鉴权或审计失败无材料/链接 |
| #47 DELETE /files/{id} | 本人；仅未关联文件 | 成功响应待正式契约补充 | ER §7 明确已引用 409，API 需补业务码和成功响应 |
| #39 PUT /admin/users/{id}/roles | R4；roles、reason | 200 userId、roles；写角色变更审计 | 409 LAST_ADMIN |

> 以上仅是核心接口摘要，完整字段及异常见 [API §3](api-design.md#3-端点详述)、[API §1.3](api-design.md#13-统一错误模型)。无线上申请的现场核验记录如何创建、关联、读取仍待 X06 决定，不能仅凭客户端传入的 verificationMethod 或布尔字段认定已核验。

## 5. 关键业务流程及三方一致性

### 5.1 无线上申请的现场交付（FR-07/10/11、UC-07/10/11、D05/D06/D07、S01）

1. 接收：R3 在本点实际接收物品后发起 #14，允许无招领帖。登记号生成、已入库状态、接收经手及审计同事务提交。失败不生成成功回执。
2. 核验：工作人员根据最小归属证明作出核验决定，记录核验人、时间和结论；在线申请可关闭，申请号可空。具体记录与接口待 X06 联审，不伪造 claim_application。
3. 交付：核验通过后实际交付，再由 R3 二次确认调用 #21。在事务内锁定同一登记，检查本点授权、IN_STORAGE、服务端核验事实、无未结争议和其他阻塞申请。只核验未交付时继续保留 IN_STORAGE。
4. 成功：交付记录、CLAIMED 状态、经手及审计在一笔事务中提交。库层 UNIQUE 禁止第二笔有效交付；任一必要写入失败回滚。
5. 重试：同一合法请求在响应丢失或服务重启后仍应取得原结果。不同请求不得冒用已有交付结果；独立第二次交付拒绝且原记录不变。具体重放范围及持久化边界见 HLD-02/03。
6. 扩展：通知默认在事务提交后独立处理；本地投递待办写入失败与外部投递失败分别验收，均不改变已提交的交付或裁定事实。关闭可选模块不放行未结争议；若改变事务边界，须先确认需求及契约变更。

```mermaid
flowchart TD
    A["R3 实际接收物品"] --> B["#14 登记：状态 IN_STORAGE"]
    B --> C["现场核验：记录决定（X06 待统一）"]
    C --> D{"已实际交付并二次确认？"}
    D -- 否 --> E["仍为 IN_STORAGE，无交付记录"]
    D -- 是 --> F["#21 锁定登记，复查权限及全部守卫"]
    F --> G{"守卫满足？"}
    G -- 否 --> H["拒绝，原记录不变"]
    G -- 是 --> I["同事务提交交付、状态、经手、审计"]
    I --> J{"写入成功？"}
    J -- 否 --> K["整体回滚"]
    J -- 是 --> L["CLAIMED；返回唯一交付结果"]
    L --> M["已启用通知在提交后异步处理"]
```

该流程图为整合走查图，不替代现有分析模型的 D05/D06/D07 原图。

### 5.2 跨设计追溯与验收入口

| 需求/用例 | 架构责任模块 | ER 数据及约束 | API | 拟验收结果 |
| --- | --- | --- | --- | --- |
| FR-01/02/04、UC-01/02/04 | 寻物、招领与查询 | lost_item_post、found_item_post、post_image | #4、#8、#12 | 发布及检索，公开记录不含私密字段；发布不创建登记 |
| FR-05/06/07/08/21、UC 同号 | 暂存与现场认领 | storage_location、custody_record、custody_event | #6、#13～17、#41～44 | 本点接收、唯一编号、经手时间线；未核实点位不给移交指引 |
| FR-09/10/12、UC 同号 | 暂存、证明材料、账户授权审计 | ownership_evidence、claim_review、file_object、audit_log | #7、#25～27、#45～47；现场核验待 X06 | 拒绝自审、越权及审计失败；撤权后的下载被拒 |
| FR-11、UC-11 | 暂存与现场认领 | custody_record、handover_record、custody_event、audit_log；交付唯一 | #21、幂等约定 | 允许无申请现场交付；仅核验不改为已领取；并发只一次成功 |
| FR-14/15、UC 同号（预留） | 暂存与现场认领 | claim_dispute、claim_dispute_claim、item_disposition_record | #18～20、#28～29 | 未结争议阻断交付；维持继续冻结；异人审批，未配置规则不处置 |
| FR-13/25、UC 同号（预留） | 通知 | notification、notification_outbox（候选） | #30～32 | 按事件、接收人、渠道防重；关闭或失败不改变核心业务结果 |
| FR-16/17/22、UC 同号 | 寻物招领、信息治理 | lost_item_post、item_tip、content_report、moderation_record | #9～11、#33～37 | 本人维护、线索检验、下架恢复留历史 |
| FR-23/24、UC 同号 | 账户授权、发布查询 | user_account、role、audit_log；检索关联表与索引 | #1～4、#38～40；UC-24 复用业务接口 | 越权拒绝；撤权下一请求生效；性能按经确认的验收口径评估 |

完整需求覆盖与 AC 关系以 [追溯矩阵 v1](../requirements/traceability-matrix-v1.md) 和 [API §5](api-design.md#5-与需求的追溯) 为准。本表用于联审跨层协作，不宣称所有业务已经实现或测试通过。

## 6. 安全、可靠性及部署验收

- 认证：校园身份源未获授权时不得建立未验证会话；已批准的演示认证需独立核验，不应视为校园认证故障时无条件降级。#1 草稿的白名单回退须对齐架构（HLD-05）。
- 权限：服务端按角色、本人/本点、对象状态与字段白名单校验；R4 不等于全权限；角色变更下一次请求生效。审计日志不得替代经手记录。
- 隐私：公开描述与私有特征分离；公开响应不得含内部库位、原始材料和联系方式。材料读取须逐次鉴权并审计；失败不返回内容、引用或临时直链。文件类型、大小、关联及删除遵循契约。
- 数据一致性：登记换号不重复落库、交付与经手/审计同成同败、重放不新增事实；数据库唯一/部分唯一约束和应用守卫共同保证。
- 外部集成：优先核实校园认证和候选邮件服务的授权，依赖故障不绕过鉴权或撤销已提交业务；通知默认按开关处理。
- 部署与恢复：Docker Compose 单机、HTTPS，服务与数据存储隔离、密钥不入库；数据库和对象存储在同一恢复点备份，用合成材料验证原引用和审计。
- 性能与可用性：按 SRS §9.2 准备发布检索、移动浏览器与首次任务走查；1000 条数据、100 次检索 P95 ≤3s 为拟议口径，未经评审不写成已批准指标或测试结果。

## 7. 整合联审发现与待决事项

下表是本次从仓库设计文档发现的差异或未决事项，不是运行时缺陷报告。不修改各专项源文档、不代表已有团队裁决。HLD 编号仅用于本次联审。

| 编号 | 当前证据与待决问题 | 建议处理 / 责任人 | 定稿影响 |
| --- | --- | --- | --- |
| HLD-01 | 架构 §1/ADR 采用 PostgreSQL 17；ER 首页写 16 | 徐千顺、宋新悦统一目标版本（建议以 ADR 为起点），核对迁移、镜像与测试环境 | 部署与数据设计版本 |
| HLD-02 | 架构 v0.2 §3.3 已说明当前授权、操作者、真实对象及请求内容隔离；ER §7 的 key + 路由模板未完整表达隔离 | 宋新悦、孟圣雨联审持久化约束与当前授权；不同操作者或对象不得取得原响应 | 幂等契约 |
| HLD-03 | ER §7 在业务提交后保存响应，API §1.4 要求同一键返回原结果；两步间宕机存在设计缺口 | 徐千顺、宋新悦、孟圣雨约定同事务持久化或从持久业务事实重建响应，明确恢复和过期处理 | 交付契约 |
| HLD-04 | API v1.0 §1.3 审计失败为 503 AUDIT_FAILED，但 #14 写 DEPENDENCY_UNAVAILABLE；OpenAPI #47 已声明 204 和已关联文件 409，Markdown §3.12 仍缺对应数字口径 | 孟圣雨核对审计错误码及 #47 的 Markdown / OpenAPI / ER 一致性；正式契约已入库，剩余问题待联审 | API 一致性 |
| HLD-05 | API #1 提到校园认证故障后的白名单回退；架构要求获事先授权并独立验证 | 徐千顺、孟圣雨明确批准条件、环境隔离及未获批准的拒绝路径 | 认证安全 |
| X06 | ER §4.5 允许 ownership_evidence.claim_application_id 可空，现场证据可只关联 custody_record_id；附录 A / 原 ER 图的 CLAIM_APPLICATION → OWNERSHIP_EVIDENCE 关系却要求每条证据恰好关联一份申请。另 claim_review 及 API 审核仍以 claimId 为主，现场核验决定缺少最终承载结构 | 王长今协调业务决策，宋新悦与孟圣雨、徐千顺统一记录结构、关联、核验接口及权限；原图由数据库负责人在裁决后修订。现场路径不得伪造线上申请；本次仅登记图文差异，不提前确定表结构 | 现场核验定稿 |
| X08 | API #21 暂以 PENDING/NEED_MORE 为阻塞集合，实际规则待裁决 | 共同核对争议冻结、复查守卫、有效申请分类与已处置拒绝；不以临时值代替最终规则 | 交付定稿 |
| X09 | 争议维持、撤回、裁定及申请终态约束尚有待裁决分支 | 王长今协调需求复核，宋新悦和孟圣雨统一状态迁移、历史及权限 | 扩展功能定稿 |
| X12 / ER TBD-07 | ER §5 E17 允许通知由交付、争议等业务事件触发，notification.event_id 指向业务事件而非申请；附录 A / 原 ER 图的 CLAIM_APPLICATION → NOTIFICATION 关系却要求每条通知恰好关联一份申请。ER/API 暂按事件、接收人、渠道分记录，D11 仍有旧表达；outbox 是否采用待确认 | 宋新悦与孟圣雨、徐千顺共同核对事件来源、可选申请关联、原图基数及通知粒度；不得为非申请事件伪造申请。原图与投递机制在裁决后各自修订，保持核心业务与通知失败隔离 | 通知功能定稿 |
| HLD-06 | ADR 仅 #67 六项已 Accepted，#73 四项补充提案仍待联审；API v1.0 已入库但仍待评审签字；ER、需求及概要设计的课堂签字凭证另行登记 | 各负责人根据真实评审结论更新状态；王长今登记整合稿复审与课堂签字，需求签字另在 #62 留档 | 文档正式签署 |

其他 X/TBC/TBD 条目继续沿用 [模型一致性记录](../reviews/model-consistency.md)、[ER §8](er-design.md#8-待确认事项) 及 SRS，不因本表未列出而默认关闭。

## 8. 联合验证与下一阶段交接

| 编号 | 联审/后续验收场景 | 预期结果 |
| --- | --- | --- |
| HLD-T01 | 无招领帖登记，线上认领和通知关闭 | 生成唯一编号与 IN_STORAGE，同事务写接收经手、审计 |
| HLD-T02 | 无在线申请，完成现场核验但未实际交付 | 仍为 IN_STORAGE，不产生交付记录；核验事实可追溯 |
| HLD-T03 | 本点授权人员实际交付、二次确认 | 只产生一笔交付，交付记录、CLAIMED、经手、审计一致 |
| HLD-T04 | 首次正常并发交付：同一已入库登记已满足全部交付守卫，不存在其他状态变更或故障注入；2～10 个合法独立请求使用不同幂等键并发二次确认（AC-11-3、NFR-REL-01） | 恰好一笔成功，其余返回 409（API §1.4/#21 的 HANDOVER_CONFLICT）；最终为 CLAIMED，仅一条交付记录及对应成功经手、审计，冲突方不追加成功经手、不覆盖原记录；全部失败不通过 |
| HLD-T04b | 已领取后，使用新幂等键再次发起独立交付（AC-11-2） | 409 ALREADY_CLAIMED；原交付 ID、时间、经手人及状态不变，不新增成功交付或经手 |
| HLD-T05 | 同一合法操作者、登记、请求及键，响应丢失或重启后重试 | 原交付 ID 与时间不变，只有一笔成功交付及成功经手/审计；不增加业务事实 |
| HLD-T06 | 用相同键切换到另一登记、变更请求内容或使用不同操作者 | 不得泄露之前的响应或代替当前请求；按当前鉴权和最终契约拒绝冲突或独立处理 |
| HLD-T07 | 审计写入失败；模拟交付事务必要写入失败 | 不产生成功交付、不改变已入库状态，无成功经手留痕 |
| HLD-T08 | 未结争议、已处置、越点、核验未通过 | 拒绝交付；解除冻结后仍复查其他守卫 |
| HLD-T09 | 对同一材料两次访问、撤权后访问、审计故障及已引用文件删除 | 两次合法访问两条审计；撤权或审计失败不返内容；已引用删除 409 |
| HLD-T10 | 合成材料随 DB/对象存储配套备份恢复 | 原引用可按授权读取、内容一致，审计正常；无权限不得读取 |
| HLD-T11 | 未授权外部认证/通知不可用；未启用 P2 功能 | 不绕过认证；扩展功能不改变核心业务事实 |
| HLD-T11a | 已获批通知启用后，分别注入本地待办写入失败和外部投递失败（AC-11-1、AC-13-2） | 均不改变已提交的交付/裁定结果；已保存的站内通知仍可查，不虚报外部送达；投递恢复方案待联审 |

以上为设计走查及后续测试计划，无运行结果。正式测试用例应继续使用 SRS 的 AC 编号追溯。

### 8.1 增量交接

| 增量 | 主要可运行功能切片 | 交付证据 |
| --- | --- | --- |
| M1 信息发布与检索 | 身份权限、发布、公开检索及本人维护 | 按用户故事走通端到端、公开字段验证 |
| M2 暂存与归属核验 | 登记、库存、无申请核验、现场交付、经手查询 | 核心业务联调、事务回滚、并发及权限验证 |
| M3 异常闭环与外部集成 | 仅实施已获批的争议、处置、通知、治理与外部服务 | 实际获授权的联调及故障隔离记录 |

此为已有架构增量的交接摘要。具体迭代计划见 [迭代计划 v0.1](../process/iteration-plan.md)，按预计两周半开发周期安排；开工日期与详细设计构件按实际进度确认。

## 9. 评审、签字与版本维护

| 评审对象 | 负责人 | 已有记录 / 本轮结果 |
| --- | --- | --- |
| 系统架构、ADR | 徐千顺 | #67 六项已批准，#73 v0.2 已合并；四项补充提案待联审，整合复审待登记 |
| 数据库及 ER | 宋新悦 | #69 已获组内批准并合并；本轮整合复核待登记 |
| API 契约 | 孟圣雨 | #77 v1.0 及 YAML/JSON 已合并；契约评审签字与本轮整合复核待登记 |
| 需求与设计一致性、概要设计整合 | 王长今 | 2026-12-22 团队评审通过；具体评审记录与教师签字凭证待归档 |

团队已于 2026-12-22 通过本整合稿评审（项目负责人确认），待归档具体参加人员与评审凭证；教师签署仍需单独登记。第 7 节待决事项不因本次文档评审而自动关闭。所有设计文档按项目 PR 流程维护；变更需求需按 [需求变更管理](../process/change-management.md) 另行登记。关联 [Issue #62](https://github.com/wwwchangjin/campus-lost-found-system/issues/62) 仅用于需求阶段签署及遗留材料，不替代概要设计签字。

| 签署环节 | 实际签署人及日期 | 结论 / 凭证 |
| --- | --- | --- |
| 概要设计组内评审 | 2026-12-22；具体评审人及原始凭证待归档 | 团队评审通过（项目负责人确认） |
| 概要设计正式签署 | 待登记 | 待取得签署凭证 |

## 附录 A. 数据库 ER 图（现有图源快照）

下图为 [PR #69](https://github.com/wwwchangjin/campus-lost-found-system/pull/69) 合并后 ER 原图的展示快照，图形定义保持不变，仅同步目录注释。唯一维护入口为 [models/data/er-diagram.mmd](../../models/data/er-diagram.mmd)，后续从该图源生成预览；发布含内嵌快照的版本前必须核对快照与独立图源是否一致。

**图文差异说明（见 §7 X06、X12）：** 快照中 CLAIM_APPLICATION 与 OWNERSHIP_EVIDENCE、NOTIFICATION 均画为申请端恰好一份，与 ER §4.5 的证据仅关联登记路径及 §5 E17 的非申请业务事件通知不一致。两条线均保留为原图快照，不视作已裁决设计；不得为无申请核验或非申请业务事件伪造申请。待数据库负责人协调裁决并更新独立图源后，同步快照。

```mermaid
erDiagram
    %% 校园失物招领与暂存认领系统 ER 图（草稿 v0.1）
    %% 依据：SRS v3.0 §7、docs/design/design-input-v0.1.md §3、models/class/class-diagram.drawio（E-01～E-17）、docs/design/api-design.md §1.8（英文枚举）
    %% 主键 PK / 外键 FK / 唯一 UK；多态引用（type+id）不建外键，见 docs/design/er-design.md §4.6

    USER_ACCOUNT {
        uuid account_id PK
        varchar campus_identity_key UK
        varchar display_name
        account_status status
        timestamptz created_at
        timestamptz updated_at
    }

    ROLE {
        uuid role_id PK
        varchar name UK
    }

    USER_ACCOUNT_ROLE {
        uuid account_id PK,FK
        uuid role_id PK,FK
        timestamptz granted_at
        uuid granted_by FK
    }

    ROLE_PERMISSION {
        uuid role_id PK,FK
        varchar permission_code PK
    }

    STORAGE_LOCATION {
        uuid location_id PK
        varchar name
        varchar address
        text service_hours
        boolean accepts_storage
        varchar contacts
        storage_verification_status verification_status
    }

    LOST_ITEM_POST {
        uuid post_id PK
        uuid publisher_id FK
        item_category category
        timestamptz lost_at
        varchar lost_location
        text description
        search_status search_status
        search_status previous_status
        timestamptz created_at
        timestamptz updated_at
    }

    FOUND_ITEM_POST {
        uuid post_id PK
        uuid publisher_id FK
        timestamptz found_at
        varchar found_location
        text public_description
        text private_features
        publication_status publication_status
        publication_status previous_status
        timestamptz created_at
        timestamptz updated_at
    }

    CUSTODY_RECORD {
        uuid record_id PK
        varchar registration_no UK
        uuid found_item_post_id FK,UK
        uuid storage_location_id FK
        varchar storage_place
        item_category category
        timestamptz received_at
        uuid registrar_id FK
        custody_status status
        int version
        timestamptz created_at
        timestamptz updated_at
    }

    CUSTODY_EVENT {
        uuid event_id PK
        uuid custody_record_id FK
        custody_event_type type
        uuid handled_by FK
        timestamptz occurred_at
        text result
    }

    CLAIM_APPLICATION {
        uuid application_id PK
        varchar application_no UK
        uuid custody_record_id FK
        uuid applicant_id FK
        timestamptz submitted_at
        claim_status status
        int version
        timestamptz created_at
        timestamptz updated_at
    }

    OWNERSHIP_EVIDENCE {
        uuid evidence_id PK
        uuid claim_application_id FK
        uuid custody_record_id FK
        uuid file_id FK,UK
        evidence_type type
        text description
        timestamptz submitted_at
    }

    FILE_OBJECT {
        uuid file_id PK
        uuid owner_id FK
        file_purpose purpose
        varchar storage_key
        varchar mime_type
        bigint size_bytes
        file_status status
        timestamptz created_at
        timestamptz deleted_at
    }

    POST_IMAGE {
        uuid image_id PK
        uuid file_id FK,UK
        varchar target_type
        uuid target_id
        int sort_order
        timestamptz created_at
    }

    CLAIM_REVIEW {
        uuid review_id PK
        uuid claim_application_id FK
        uuid reviewer_id FK
        review_decision decision
        text reason
        timestamptz reviewed_at
    }

    HANDOVER_RECORD {
        uuid handover_id PK
        uuid custody_record_id FK,UK
        uuid claim_application_id FK,UK
        uuid handled_by FK
        timestamptz handed_over_at
        varchar verification_method
    }

    CLAIM_DISPUTE {
        uuid dispute_id PK
        uuid custody_record_id FK
        uuid opened_by FK
        dispute_status status
        dispute_resolution resolution_code
        uuid resolved_by FK
        text resolution
        timestamptz opened_at
        timestamptz resolved_at
    }

    CLAIM_DISPUTE_CLAIM {
        uuid dispute_id PK,FK
        uuid claim_application_id PK,FK
        timestamptz linked_at
    }

    ITEM_DISPOSITION_RECORD {
        uuid disposition_id PK
        uuid custody_record_id FK
        varchar rule_version
        uuid initiator_id FK
        uuid approver_id FK
        varchar method
        disposition_status status
        timestamptz processed_at
    }

    NOTIFICATION {
        uuid notification_id PK
        uuid recipient_id FK
        uuid event_id
        notification_event_type event_type
        notification_channel channel
        delivery_status delivery_status
        varchar template_code
        int attempt_count
        varchar receipt_id
        timestamptz read_at
        timestamptz created_at
        timestamptz sent_at
    }

    ITEM_TIP {
        uuid tip_id PK
        uuid lost_item_post_id FK
        uuid submitted_by FK
        timestamptz seen_at
        varchar seen_location
        text description
        item_tip_status status
        timestamptz created_at
    }

    CONTENT_REPORT {
        uuid report_id PK
        uuid reporter_id FK
        varchar target_type
        uuid target_id
        report_type type
        text reason
        report_status status
        report_resolution resolution
        uuid resolved_by FK
        timestamptz resolved_at
        timestamptz created_at
    }

    MODERATION_RECORD {
        uuid moderation_id PK
        varchar target_type
        uuid target_id
        uuid report_id FK
        varchar source
        text reason
        uuid operated_by FK
        varchar previous_status
        timestamptz taken_down_at
        timestamptz restored_at
        uuid restored_by FK
    }

    AUDIT_LOG {
        uuid log_id PK
        uuid actor_id FK
        varchar action
        varchar target_type
        uuid target_id
        text result
        jsonb detail
        timestamptz occurred_at
    }

    IDEMPOTENCY_KEY {
        varchar idem_key PK
        varchar endpoint PK
        varchar request_hash
        int response_status
        jsonb response_body
        timestamptz created_at
        timestamptz expires_at
    }

    NOTIFICATION_OUTBOX {
        uuid outbox_id PK
        uuid notification_id FK
        int attempts
        timestamptz next_attempt_at
        text last_error
    }

    USER_ACCOUNT ||--o{ USER_ACCOUNT_ROLE : "授予角色"
    ROLE ||--o{ USER_ACCOUNT_ROLE : "被授予"
    ROLE ||--o{ ROLE_PERMISSION : "包含权限"
    USER_ACCOUNT ||--o{ LOST_ITEM_POST : "发布寻物"
    USER_ACCOUNT ||--o{ FOUND_ITEM_POST : "发布招领"
    USER_ACCOUNT ||--o{ CUSTODY_RECORD : "登记"
    USER_ACCOUNT ||--o{ CUSTODY_EVENT : "经手"
    USER_ACCOUNT ||--o{ CLAIM_APPLICATION : "申请"
    USER_ACCOUNT ||--o{ CLAIM_REVIEW : "审核"
    USER_ACCOUNT ||--o{ HANDOVER_RECORD : "交付"
    USER_ACCOUNT ||--o{ CLAIM_DISPUTE : "发起或裁定"
    USER_ACCOUNT ||--o{ ITEM_DISPOSITION_RECORD : "发起或审批"
    USER_ACCOUNT ||--o{ NOTIFICATION : "接收"
    USER_ACCOUNT ||--o{ ITEM_TIP : "提供"
    USER_ACCOUNT ||--o{ CONTENT_REPORT : "举报或处理"
    USER_ACCOUNT ||--o{ MODERATION_RECORD : "核查/下架/恢复"
    USER_ACCOUNT ||--o{ FILE_OBJECT : "上传"
    CONTENT_REPORT |o--o| MODERATION_RECORD : "对应核查"
    USER_ACCOUNT |o--o{ AUDIT_LOG : "操作留痕"
    STORAGE_LOCATION ||--o{ CUSTODY_RECORD : "保管"
    FOUND_ITEM_POST |o--o| CUSTODY_RECORD : "对应"
    CUSTODY_RECORD ||--o{ CUSTODY_EVENT : "经手历史"
    CUSTODY_RECORD ||--o{ CLAIM_APPLICATION : "受理申请"
    CUSTODY_RECORD ||--o| HANDOVER_RECORD : "有效交付"
    CUSTODY_RECORD ||--o{ CLAIM_DISPUTE : "发起争议"
    CUSTODY_RECORD ||--o{ ITEM_DISPOSITION_RECORD : "逾期处置"
    CLAIM_DISPUTE ||--o{ CLAIM_DISPUTE_CLAIM : "涉及申请"
    CLAIM_APPLICATION ||--o{ CLAIM_DISPUTE_CLAIM : "被争议"
    CLAIM_APPLICATION ||--o{ OWNERSHIP_EVIDENCE : "提交证据"
    CLAIM_APPLICATION ||--o{ CLAIM_REVIEW : "历次审核"
    FILE_OBJECT |o--o| OWNERSHIP_EVIDENCE : "证明材料"
    FILE_OBJECT |o--o| POST_IMAGE : "公开配图"
    CLAIM_APPLICATION |o--o| HANDOVER_RECORD : "对应交付"
    CLAIM_APPLICATION ||--o{ NOTIFICATION : "触发通知"
    LOST_ITEM_POST ||--o{ ITEM_TIP : "收到线索"
    NOTIFICATION ||--o| NOTIFICATION_OUTBOX : "待投递"
```

## 附录 B. 完整 API 端点索引（47 个）

来源：[API v1.0 §2](api-design.md#2-端点总表)，已与 [OpenAPI YAML](api/openapi.yaml) 的操作清单核对；此处保留编号、方法、原相对路径、权限及追溯映射，详细请求、响应与错误码见契约。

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
| 46 | GET | `/files/{id}/content` | 按用途（公开图 R1；材料 R3/R4 逐次审计） | UC-10 / FR-12 |
| 47 | DELETE | `/files/{id}` | 本人 | 通用 |

## 附录 C. 设计资料索引

| 来源 | 版本或 PR |
| --- | --- |
| [需求分析规约](../requirements/requirements-analysis-specification.md) | [#70](https://github.com/wwwchangjin/campus-lost-found-system/pull/70) |
| [需求追溯矩阵 v1](../requirements/traceability-matrix-v1.md)、[设计输入](design-input-v0.1.md) | [#63](https://github.com/wwwchangjin/campus-lost-found-system/pull/63) |
| [类图](../../models/class/class-diagram.drawio)、[状态图说明](../../models/state/README.md)、[顺序图索引](../../models/sequence/README.md) | [#56](https://github.com/wwwchangjin/campus-lost-found-system/pull/56)、[#54](https://github.com/wwwchangjin/campus-lost-found-system/pull/54)、[#58](https://github.com/wwwchangjin/campus-lost-found-system/pull/58) |
| [架构设计](architecture-design.md)、[架构图 SVG](../../models/architecture/system-architecture.svg)、[ADR](adr/0001-modular-monolith.md) | [#67](https://github.com/wwwchangjin/campus-lost-found-system/pull/67)、[#73](https://github.com/wwwchangjin/campus-lost-found-system/pull/73) |
| [数据库设计](er-design.md)、[ER 图](../../models/data/er-diagram.mmd) | [#69](https://github.com/wwwchangjin/campus-lost-found-system/pull/69) |
| [API 接口设计](api-design.md)、[OpenAPI](api/README.md) | [#65](https://github.com/wwwchangjin/campus-lost-found-system/pull/65)、[#77](https://github.com/wwwchangjin/campus-lost-found-system/pull/77) |
| [CRC 卡](../../models/class/crc-cards.md)、[活动图](../../models/activity/README.md) | [#78](https://github.com/wwwchangjin/campus-lost-found-system/pull/78) |
