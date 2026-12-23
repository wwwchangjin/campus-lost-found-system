# 校园失物招领与暂存认领系统——核心业务顺序图

**课程阶段：** 第 12 周 · 项目分析建模
**文档版本：** v0.4（2026-12-23 按复审意见补 D04 通知范围、D07 事务内锁定复查/版本条件/审计回滚/提交后通知；仍待组内评审）
**源文件类型：** Mermaid（`sequenceDiagram`）源码，可直接渲染，满足提交的图片类型要求
**编写日期：** 2026-12-03
**负责角色：** C · 顺序图（核心业务交互 + 模型质量检查）
**依据：** SRS v3.0（`docs/requirements/srs-v3.0.md`，FR-01～FR-25 = US = UC，编号沿用 v0.2 对齐结果）、`docs/requirements/use-cases.md`（UC-01～UC-25）、`docs/process/uml-modeling-conventions.md`（main，命名与跨图规则）

> **编号口径：** 本文件图题同时标注 `UC-xx` 与 `FR-xx`。由于 SRS 已统一为 `FR = US = UC` 同号，图中每个用例的编号与其需求条目编号一致。
> **命名口径：** 生命线一律采用 `对象名:类名`，类名取约定文件 §1 的英文名（`CustodyRecord`、`ClaimApplication` 等）；参与者用中文角色名（失主、拾得者、暂存点工作人员、系统管理人员）。
> **待确认标注：** 涉及 SRS §11.1 待确认事项的场景，在图注中以【待确认：TBC-xx】标明，不把未确认规则画成既定流程。

---

## 0 建模说明

### 0.1 覆盖范围

围绕约定文件 §3 的六条跨图规则，为 25 个用例中的 **24 个**给出交互视图（UC-24 为性能/易用性非功能用例，不产生业务交互，改由 NFR 验证矩阵覆盖，见 §3.1）。共 13 张图，覆盖五条业务主线：寻物、招领与移交、暂存与入库、认领与交付、治理与通知。

**文件组织：** 13 张图各自保存为 `models/sequence/Dxx-*.mmd`（Mermaid 源文件，按评审要求单独提交，便于逐张评审与复用）；本文件只保留图注、覆盖表与质量检查，不再内嵌图块，避免同一张图存在两份源文件、改一处漏一处。

### 0.2 生命线清单

**参与者（Actor）与外部系统：**

| 名称 | 类型 | 说明 |
|---|---|---|
| 失主 / 拾得者 / 认领申请人 | 参与者 | 同一 `UserAccount` 在不同业务中的身份（约定 §2.2） |
| 暂存点工作人员 | 参与者 | 持有 `Role` 中的工作人员权限 |
| 系统管理人员 | 参与者 | 持有 `Role` 中的管理权限 |
| 外部消息服务 | 外部系统 | 邮件/短信/微信任一渠道（TBC-04 待选型） |
| 系统调度 | 外部触发 | 到期扫描的定时任务，仅 D09 使用 |

**边界对象（本次补充，需类图负责人 A 确认是否纳入类图）：**

| 生命线 | 职责 | 涉及图 |
|---|---|---|
| `ui:WebUI` | 师生端页面（发布、检索、详情、认领） | D01–D03、D06、D10–D13 |
| `wb:WorkbenchUI` | 工作人员工作台（登记、审核、交付） | D04、D05、D06、D07、D08、D10 |
| `admin:AdminUI` | 管理后台（争议裁定、处置审批、信息下架） | D08、D09、D12 |

**控制对象（本次补充，职责写在此处，名称待 A 同步到类图）：**

| 生命线 | 职责 | 涉及图 |
|---|---|---|
| `postSvc:PostService` | 发布校验、检索、详情读取与公开字段装配 | D01–D03、D10、D13 |
| `custodySvc:CustodyService` | 登记编号生成、接收确认、库存查询、交付落库 | D03–D05、D07 |
| `claimSvc:ClaimService` | 申请受理、补证、审核、交付前守卫校验 | D06、D07、D09 |
| `authz:AuthzService` | 角色与字段级权限判定、证据访问授权 | D02、D04、D06、D08、D10、D12 |
| `notifySvc:NotificationService` | 站内通知生成、外部渠道投递与重试 | D04、D06、D07、D11、D13 |
| `contentSvc:ContentService` | 举报受理与公开信息下架 | D12 |
| `dispositionSvc:DispositionService` | 到期候选扫描与处置落库 | D09 |

**实体对象（约定 §1 的 17 个分析类）：** 其中 15 个作为生命线出现；`UserAccount` 与 `Role` 由 `authz` 内部引用、未单独出生命线。已出现的 15 个：`post:LostItemPost`、`found:FoundItemPost`、`storage:StorageLocation`、`custody:CustodyRecord`、`claim:ClaimApplication`、`evidence:OwnershipEvidence`、`review:ClaimReview`、`handover:HandoverRecord`、`event:CustodyEvent`、`dispute:ClaimDispute`、`disposition:ItemDispositionRecord`、`notification:Notification`、`tip:ItemTip`、`report:ContentReport`、`audit:AuditLog`。

### 0.3 状态归属速查（画图时的判据）

| 对象 | 它管的状态 | 不该由它表达 |
|---|---|---|
| `LostItemPost` | 寻找中 / 已找回 / 已关闭 / 已下架 | 实物是否入库 |
| `FoundItemPost` | 公开可见性（发布 / 待核实 / 已下架） | 实物保管状态 |
| `CustodyRecord` | 待接收 / 已入库 / 争议待复核 / 已领取 / 已处置 | 认领审核进度 |
| `ClaimApplication` | 待审核 / 需补充 / 通过 / 不通过 / 已失效 | 实物去向 |
| `ClaimDispute` | 待复核 / 已裁定（结论） | 交付是否完成 |

### 0.4 图注约定

每张图给出：**对应用例与需求**、**前置条件**、**主成功场景**、**异常/备选分支**。消息命名统一为「动词 + 宾语」，返回消息用 `-->>`；守卫条件写在消息名或 `Note` 中，便于与状态图对照。

---

## 1 图清单

| 图号 | 图名 | 用例 | 需求 | 覆盖要点 |
|---|---|---|---|---|
| D01 | 发布寻物信息 | UC-01 | FR-01 | 必填校验、敏感串遮蔽、`LostItemPost` 状态初始化 |
| D02 | 检索与查看暂存状态 | UC-02、UC-03 | FR-02、FR-03 | 公开字段白名单（UC-12 约束）、`CustodyRecord` 三态展示、更新时间 |
| D03 | 发布拾物与查询移交渠道 | UC-04、UC-05 | FR-04、FR-05 | 公开/非公开分离、暂存点「已核实」过滤 |
| D04 | 接收确认与移交回执 | UC-06、UC-07 | FR-06、FR-07 | 工作人员确认、编号冲突重试（不产生第二条记录）、`CustodyEvent`、回执通知、拾得者主动查询 |
| D05 | 现场登记与库存查询 | UC-07、UC-08、UC-21 | FR-07、FR-08、FR-21 | 无 `FoundItemPost` 的现场路径、库存过滤、经手时间线、登记与查看审计 |
| D06 | 认领申请、补证与审核 | UC-09、UC-10、UC-18、UC-19、UC-20 | FR-09、FR-10、FR-18、FR-19、FR-20 | 申请开关、证据留痕、自审拒绝、审核三分支、进度隔离 |
| D07 | 交付确认与防重复领取 | UC-11 | FR-11 | 交付守卫、并发 409 且不覆盖原记录、`HandoverRecord` 唯一 |
| D08 | 多人认领争议复核 | UC-14 | FR-14 | 争议锁定交付、管理员裁定、裁定后补记经手与通知 |
| D09 | 逾期物品处置 | UC-15 | FR-15 | 规则未配置不处置、未结申请/争议守卫、双人审批（审批人 ≠ 发起人） |
| D10 | 证据访问与字段过滤 | UC-12、UC-23 | FR-12、FR-23 | 角色判定、403 安全响应、材料访问审计 |
| D11 | 通知与外部渠道 | UC-13、UC-25 | FR-13、FR-25 | 站内与外部并行、多渠道逐条状态、失败重试、不宣称送达 |
| D12 | 举报与信息下架 | UC-22 | FR-22 | 举报合并、已下架不可举报、误下架恢复、可见性变更与留痕 |
| D13 | 寻物维护与线索反馈 | UC-16、UC-17 | FR-16、FR-17 | 仅本人可改、已下架只读、线索敏感信息拦截、已结束不接受线索 |

---

## 2 顺序图

### D01 发布寻物信息

**对应：** UC-01 / FR-01　**前置：** 用户已登录且为普通用户
**主成功：** 寻物信息以「寻找中」保存并出现在公开检索中
**异常：** 必填缺失不落库；描述含证件号/完整学号时要求遮蔽后入库

**图源：** [`D01-publish-lost-post.mmd`](D01-publish-lost-post.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D01-publish-lost-post.mmd -o D01-publish-lost-post.png`，或粘贴到 mermaid.live 预览。


> 校验点在 `ui` 与 `postSvc` 两处：前端拦明显缺项，服务端兜底，避免绕过页面直接调用接口。

### D02 检索与查看暂存状态

**对应：** UC-02 / FR-02、UC-03 / FR-03（UC-12 的公开字段约束在此体现，完整覆盖见 D10）
**前置：** 存在可公开的招领/寻物记录
**主成功：** 只返回白名单字段，详情页按 `CustodyRecord` 实际状态展示
**异常：** 无匹配结果；发布但未接收时不得显示「已入库」

**图源：** [`D02-search-and-custody-status.mmd`](D02-search-and-custody-status.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D02-search-and-custody-status.mmd -o D02-search-and-custody-status.png`，或粘贴到 mermaid.live 预览。


> 三个 `else` 分支对应 SRS AC-03-1～3；领取地点与时段只能来自 `StorageLocation`，不得由前端拼装。
> 覆盖关系：检索段属 UC-02，详情与领取指引段属 UC-03；本图只体现 UC-12 的公开字段要求，UC-12 的非功能覆盖以 D10 为准，避免同一用例被算两次。

### D03 发布拾物与查询移交渠道

**对应：** UC-04 / FR-04、UC-05 / FR-05
**前置：** 用户已登录且为拾得者
**主成功：** 公开描述可检索，独有特征仅内部可见；展示已核实暂存点
**异常：** 无已核实暂存点时提示待核实

**图源：** [`D03-publish-found-and-handover-channel.mmd`](D03-publish-found-and-handover-channel.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D03-publish-found-and-handover-channel.mmd -o D03-publish-found-and-handover-channel.png`，或粘贴到 mermaid.live 预览。


> 发布与「实物已在库」是两件事：本图不写 `CustodyRecord`，对应约定 §3 第 1 条「发布招领和实物接收各自推进」。

### D04 接收确认与移交回执

**对应：** UC-06 / FR-06、UC-07 / FR-07（前半段）
**前置：** 实物已交到暂存点；操作者具备工作人员权限
**主成功：** 生成唯一登记编号，`CustodyRecord` 进入「已入库」，拾得者可见回执
**异常：** 编号冲突重试（≤3 次拟议）；重试耗尽返回 409 NUMBER_RETRY_EXHAUSTED、不落库、不发成功回执；匿名移交无线上回执
**备选：** 拾得者在「我的发布」主动查询接收结果，不依赖站内通知

**图源：** [`D04-receive-confirm-and-receipt.mmd`](D04-receive-confirm-and-receipt.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D04-receive-confirm-and-receipt.mmd -o D04-receive-confirm-and-receipt.png`，或粘贴到 mermaid.live 预览。


> 编号重试只改变编号，不产生第二条 `CustodyRecord`（AC-07-2）；重试耗尽返回 `409 NUMBER_RETRY_EXHAUSTED` 且不落库、不发成功回执、不写经手（与 A01、API #14 一致）。`CustodyEvent` 与 `AuditLog` 各写一条，对应约定 §2.4「当前状态与历史分开」。无招领帖现场登记时以 `opt` 跳过 `notifyReceived`，仍生成编号、经手与审计，回执查询显示未确认接收。末段是拾得者主动查询（UC-06 的「查看」），与工作人员的写入路径分开：接收确认由工作人员触发，查询由拾得者触发，两者不共用一条消息。

### D05 现场登记与库存查询

**对应：** UC-07 / FR-07（现场路径）、UC-08 / FR-08、UC-21 / FR-21
**前置：** 工作人员登录；可无对应招领信息（现场登记）
**主成功：** 登记成功；按编号/类别可查；经手时间线只读
**异常：** 普通用户访问库存接口返回 403；跨暂存点默认不可见

**图源：** [`D05-on-site-register-and-inventory.mmd`](D05-on-site-register-and-inventory.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D05-on-site-register-and-inventory.mmd -o D05-on-site-register-and-inventory.png`，或粘贴到 mermaid.live 预览。


> 现场登记允许 `foundItemPost=null`（约定 §3 第 2 条），这也是类图上 `CustodyRecord → FoundItemPost` 关联必须可空的依据（见 F-06）。登记与经手记录查看各写一条 `AuditLog`（对应 NFR-SEC-04 的 9 类关键操作）。

### D06 认领申请、补证与审核

**对应：** UC-09 / FR-09、UC-18 / FR-18、UC-19 / FR-19、UC-10 / FR-10、UC-20 / FR-20
**前置：** 物品已入库且未交付；在线认领开关状态见【待确认：TBC-06】
**主成功：** 申请进入「待审核」，审核通过后可交付；申请人只能看自己的申请
**异常：** 开关关闭转现场办理；自审被拒；超期未补失效；需补充/不通过/通过三种决定均创建 `ClaimReview`

**图源：** [`D06-claim-apply-and-review.mmd`](D06-claim-apply-and-review.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D06-claim-apply-and-review.mmd -o D06-claim-apply-and-review.png`，或粘贴到 mermaid.live 预览。


> 四个质量点：① 证据访问先写 `AuditLog` 再返回内容（SRS BR-10-2，UC-10 原文未写）；② 审核人 = 申请人时由 `claimSvc` 拒绝（BR-10-4），已画成独立 `alt` 分支，不再只写在图注里；③ 补证后状态回到「待审核」并保留补充记录；④ 三种决定（需补充/不通过/通过）都创建 `ClaimReview`（BR-10），三种决定都带理由、审核人与时间。

### D07 交付确认与防重复领取

**对应：** UC-11 / FR-11
**前置：** 物品「已入库」；认领申请已通过或现场核验已完成
**主成功：** `HandoverRecord` 唯一落库，`CustodyRecord` 转「已领取」
**异常：** 已领取拒绝（409 ALREADY_CLAIMED）、已处置拒绝（409 ALREADY_DISPOSED）、争议锁定（409 BLOCKED_BY_DISPUTE）、核验不成立（422 NOT_VERIFIED）、阻塞申请（409 BLOCKED_BY_APPLICATION，X08 待定）、并发冲突（409 HANDOVER_CONFLICT）

**图源：** [`D07-deliver-and-prevent-duplicate.mmd`](D07-deliver-and-prevent-duplicate.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D07-deliver-and-prevent-duplicate.mmd -o D07-deliver-and-prevent-duplicate.png`，或粘贴到 mermaid.live 预览。


> 现场领取（无 `ClaimApplication`）走同一分支的「现场核验已完成」判据，对应约定 §3 第 2 条；该路径需状态图同步守卫（见 F-03）。D07 已补已处置、核验不成立与阻塞申请三个拒绝分支（与 A03、API #21 一致）。确认交付后在同一事务内先锁定登记并复查本点授权、状态、核验、争议与阻塞申请，按状态与版本条件更新后写交付、经手与审计；任一必要写入或审计失败整体回滚，通知在提交后异步处理（与架构设计 §3.2、API #21 一致）。交付后通知的内容是「交付已完成」，不是「可领取」——分属两个业务事件，不能混用；并发冲突显式返回 409 且不覆盖原交付记录。

### D08 多人认领争议复核

**对应：** UC-14 / FR-14
**前置：** 同一物品存在冲突申请或冒领迹象
**主成功：** 争议期间交付被锁定；管理员裁定后解锁或转处置
**异常：** 裁定人不得处理本人申请

**图源：** [`D08-claim-dispute-review.mmd`](D08-claim-dispute-review.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D08-claim-dispute-review.mmd -o D08-claim-dispute-review.png`，或粘贴到 mermaid.live 预览。


> 争议期间 `CustodyRecord` 的「争议待复核」是交付守卫的判据（AC-14-1）；`ClaimApplication` 本身不改状态，避免出现 SRS 状态机未定义的「冻结」值（见 F-07）。裁定后必须补齐三件事：争议记录置「已裁定」、写一条 `CustodyEvent`、通知相关申请人；缺任一环节，追溯链就断在裁定这一步。

### D09 逾期物品处置

**对应：** UC-15 / FR-15
**前置：** 保管期限规则已由管理员配置并经校方确认【待确认：TBC-03】
**主成功：** 双人审批后写入 `ItemDispositionRecord`，`CustodyRecord` 转「已处置」
**异常：** 规则未配置 → 处置入口不可用；有未结争议/进行中申请 → 拒绝

**图源：** [`D09-overdue-disposition.mmd`](D09-overdue-disposition.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D09-overdue-disposition.mmd -o D09-overdue-disposition.png`，或粘贴到 mermaid.live 预览。


> 三条守卫与 AC-15-2/3 一致；「未配置规则不处置」必须是图上的显式分支，评审时应能看到系统在制度缺失下的安全行为。双人审批不是「两个角色各点一次」，图上显式校验「审批人 ≠ 发起人」，同一人代批必须被拒（BR-15-1）。

### D10 证据访问与字段过滤

**对应：** UC-12 / FR-12、UC-23 / FR-23
**前置：** 请求方已认证（或为匿名访客）
**主成功：** 公开接口只返回白名单字段；有权限者访问证据留痕
**异常：** 越权返回 403 且不返回字段；签名 URL 过期

**图源：** [`D10-evidence-access-and-field-filter.mmd`](D10-evidence-access-and-field-filter.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D10-evidence-access-and-field-filter.mmd -o D10-evidence-access-and-field-filter.png`，或粘贴到 mermaid.live 预览。


> 这是 FR-12 的「模型质量基准图」：任何涉及非公开字段的图，都应能对应到本图的权限判定与审计写入。审计顺序必须是「先写审计、再返回材料」；审计写入失败时材料不得返回（失败关闭，而不是失败放行）。

### D11 通知与外部渠道

**对应：** UC-13 / FR-13、UC-25 / FR-25
**前置：** 业务事件已发生；外部渠道配置状态见【待确认：TBC-04】
**主成功：** 站内通知可查；外部渠道成功则记录回执
**异常：** 外部失败重试 ≤3 次，状态记失败，不宣称送达

**图源：** [`D11-notification-and-external-channel.mmd`](D11-notification-and-external-channel.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D11-notification-and-external-channel.mmd -o D11-notification-and-external-channel.png`，或粘贴到 mermaid.live 预览。


> 外部失败不影响业务结论（AC-25-2）；多渠道是逐渠道记录状态，不是「一个通知一个状态」，因此 `Notification` 必须能表达「站内成功 + 微信成功 + 短信失败」这类组合（F-05 需据此调整字段）。全部外部渠道失败时站内通知仍可查，且不得宣称已送达。

### D12 举报与信息下架

**对应：** UC-22 / FR-22
**前置：** 目标信息当前可公开访问
**主成功：** 管理员核查后下架，可见性变更并留痕
**异常：** 重复举报合并；无权限操作被拒

**图源：** [`D12-report-and-takedown.mmd`](D12-report-and-takedown.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D12-report-and-takedown.mmd -o D12-report-and-takedown.png`，或粘贴到 mermaid.live 预览。


> 下架只改可见性、不删数据（BR-22-4）；恢复上架走同一入口的反向操作，本图从略。

### D13 寻物维护与线索反馈

**对应：** UC-16 / FR-16、UC-17 / FR-17
**前置：** 寻物信息存在且未下架
**主成功：** 仅发布者本人可改状态；线索进入发布者可见列表
**异常：** 非本人修改 403；已结束信息不接受新线索

**图源：** [`D13-lost-post-update-and-tip.mmd`](D13-lost-post-update-and-tip.mmd)（独立 Mermaid 源文件，可直接渲染或提交）

> 渲染方式：`npx -p @mermaid-js/mermaid-cli mmdc -i sequence-diagrams/D13-lost-post-update-and-tip.mmd -o D13-lost-post-update-and-tip.png`，或粘贴到 mermaid.live 预览。


> 线索不公开、不改变物品状态（BR-17-1/3）；通知走站内，与 D11 的渠道逻辑复用。

---

## 3 模型质量检查

### 3.1 用例覆盖检查（25/25）

| 用例 | 图 | 用况 | 用例 | 图 | 用况 |
|---|---|---|---|---|---|
| UC-01 | D01 | 覆盖 | UC-14 | D08 | 覆盖 |
| UC-02 | D02 | 覆盖 | UC-15 | D09 | 覆盖 |
| UC-03 | D02 | 覆盖 | UC-16 | D13 | 覆盖 |
| UC-04 | D03 | 覆盖 | UC-17 | D13 | 覆盖 |
| UC-05 | D03 | 覆盖 | UC-18 | D06 | 覆盖 |
| UC-06 | D04 | 覆盖 | UC-19 | D06 | 覆盖 |
| UC-07 | D04、D05 | 覆盖（线上/现场两路径） | UC-20 | D06 | 覆盖 |
| UC-08 | D05 | 覆盖 | UC-21 | D05 | 覆盖（时间线只读） |
| UC-09 | D06 | 覆盖（指引页） | UC-22 | D12 | 覆盖 |
| UC-10 | D06、D10 | 覆盖 | UC-23 | D10 | 覆盖（越权与 403） |
| UC-11 | D07 | 覆盖 | UC-24 | — | **不适用**（性能/易用性，由 SRS §9.2 验证矩阵覆盖） |
| UC-12 | D10 | 覆盖（D02 仅体现公开字段约束） | UC-25 | D11 | 覆盖 |
| UC-13 | D11 | 覆盖 | — | — | — |

**结论：** 24 个业务用例均有交互视图；UC-24 属非功能用例，不产生顺序图，需在追溯矩阵中标注「不适用」，避免被误判为漏画。

### 3.2 六项一致性检查

| 检查项 | 判据 | 结论 | 说明 |
|---|---|---|---|
| 状态归属 | 每个状态都能指明所属对象 | ✅ | 实物状态全在 `CustodyRecord`；审核状态在 `ClaimApplication`；争议在 `ClaimDispute`；`FoundItemPost` 只管可见性 |
| 交付守卫 | 无未结争议、无其他阻塞/冲突申请、核验通过才可交付 | ✅ | D07 显式查询 `ClaimDispute` 与申请状态；D09 同法守卫处置 |
| 当前 vs 历史 | 一次操作同时产生经手与审计 | ✅ | D04、D07 同时写 `CustodyEvent` 与 `AuditLog`；D10 材料访问写 `AuditLog` |
| 权限与字段 | 公开接口白名单；证据访问留痕 | ✅ | D02、D10 覆盖；403 分支均不返回字段 |
| 待确认标注 | 未确认规则不画成既定流程 | ✅ | 认领开关（D06）、通知渠道（D11）、保管期限（D09）均标 TBC |
| 编号一致性 | 图题 UC/FR 同号 | ✅ | 与 SRS v3.0（`docs/requirements/srs-v3.0.md`）一致；与 main 的 `docs/process/uml-modeling-conventions.md` §3 一致（已含 FR-02） |

### 3.3 发现的问题（交 A/B/D 处理）

| 编号 | 问题 | 证据 | 影响 | 建议 |
|---|---|---|---|---|
| **F-01** | 组内约定的工作副本仍链接 `c9946a7`（旧编号）；PR #46 的 `docs/process/uml-modeling-conventions.md` 已把 §3 换成新编号，但「归属证据只对授权人员开放」一行漏了 **FR-02**（公开检索同样受字段白名单约束） | 约定 §3；PR #46 约定文档 | 两份约定并存时 D 建矩阵会取错版本；漏 FR-02 会让检索侧的字段白名单要求无人认领 | **已修复（main）**：`docs/process/uml-modeling-conventions.md` §3 已补 `FR-02` 与 `UC-02`，本项关闭 |
| **F-02** | UC-06「查看移交接收结果」主参与者写拾得者，但接收确认动作由工作人员执行 | `use-cases.md` UC-06；D04 | 用例图参与者与顺序图触发器不一致，易被质疑 | **已裁决**：保留拾得者为「查看」主参与者，区分「工作人员写入」与「拾得者查询」；D04 已补主动查询路径，不改用例参与者 |
| **F-03** | 现场领取（`HandoverRecord` 无 `ClaimApplication`）在 UC-11 场景中未明写 | 约定 §3 第 2 条；D07 的 else 分支 | 状态图可能只承认「审核通过→交付」，现场路径成为未定义转移 | 状态图在 `CustodyRecord` 上补「现场核验完成」守卫；用例补一句备选流程 |
| **F-04** | 证据访问写审计（SRS BR-10-2）在 UC-10 场景步骤中缺失 | SRS §4 FR-10；`use-cases.md` UC-10 | 测试用例会漏掉「访问留痕」，验收时对不上 AC-10-2 | 用例场景补一步「系统记录材料访问」 |
| **F-05** | `Notification` 一个对象同时承载站内与外部渠道，外部失败时整体状态难以表达 | 约定 §1 E-14；D11 | 状态图无法给出单一「通知状态」；测试可能出现「部分成功」歧义 | **待 A 处理**：D11 已改为逐渠道状态，`Notification` 需能表达「站内成功 + 微信成功 + 短信失败」，建议拆 `channel` + `deliveryStatus` |
| **F-06** | `CustodyRecord` 与 `FoundItemPost` 的关联可空（现场登记无公开信息） | 约定 §3 第 2 条；D05 | 类图若画成 `1..1` 会与顺序图矛盾 | **已修复（main）**：类图已把 `CustodyRecord → FoundItemPost` 标为 `0..1` |
| **F-07** | 争议期间 `ClaimApplication` 的状态未定义（SRS §7.3 写「冻结（随物品争议）」） | SRS §7.3 状态机；D08 | 状态图可能出现未定义状态值 | 明确「争议抑制交付但不在 `ClaimApplication` 上加状态」，或增加「挂起」并同步 SRS |
| **F-08** | 登记编号并发的唯一性只体现在服务层重试 | SRS AC-07-2；D04 | 类图/表结构缺少唯一约束注记，模型无法证明「并发不冲突」 | **已修复（main）**：类图已在登记编号上标注 `{unique}` |
| **F-09** | 「系统调度」作为生命线在约定文件中没有对应条目 | 约定 §2.1（界面/控制对象需声明）；D09 | 评审可能质疑该对象是否应存在 | 已在 §0.2 声明其职责；请 A 决定是否作为类图中的调度类，或改为外部触发说明 |
| **F-10** | UC-24（性能/易用）无法用顺序图表达 | UC-24；SRS §9.2 | 追溯矩阵可能显示「无模型」 | 在矩阵中标注「不适用（NFR 用例）」，由验证矩阵与测试报告覆盖 |

### 3.4 给 A/B/D 的接口清单

**给 A（类图）：** ① `CustodyRecord → FoundItemPost` 为 `0..1`（F-06）；② `CustodyRecord.编号` 加 `{unique}`（F-08）；③ 确认 `Notification` 的渠道/状态字段（F-05）；④ 确认本文件补充的 7 个控制对象与 3 个边界对象是否入图（§0.2）。

**给 B（状态图）：** ① `CustodyRecord` 补「现场核验完成」守卫（F-03）；② 争议对 `ClaimApplication` 的影响方式（F-07）；③ 交付守卫（无争议、无未结申请）与 `已处置` 的前置条件，应与 D07、D09 一致。

**给 D（SRS 与追溯矩阵）：** ① 合并后以 `docs/process/uml-modeling-conventions.md` 为唯一约定版本（F-01）；② UC-06 参与者表述（F-02）；③ UC-10 补审计步骤（F-04）；④ 追溯矩阵增加「顺序图」列，UC-24 标「不适用」（F-10）。

### 3.5 本文件的复核方法

1. **渲染校验：** 13 张图逐张用 Mermaid 渲染（`mermaid.ink`），均返回 200；渲染失败即视为语法/标签错误，不进入评审。
2. **编号校验：** 每张图的 `UC-xx` 与 `FR-xx` 必须同号（SRS v0.2 规则），跨图引用的编号须能在该文档找到。
3. **生命线校验：** 每个生命线的类名必须出现在约定 §1 的 17 个类中；新增的边界/控制对象必须出现在 §0.2 清单并写明职责。
4. **分支校验：** 每个带守卫的业务（交付、处置、争议、证据访问）至少有一个 `alt` 分支表达拒绝路径，且拒绝分支不泄露受保护字段。
5. **与状态图对照：** 用登记编号、审核决定、交付结果三个业务键，核对顺序图的终态与状态图的目标状态是否一致（第 13 周建模评审时执行）。

---

### 3.6 第 12 周评审意见落实情况

| # | 评审意见 | 落实位置 | 改法 |
|---|---|---|---|
| 1 | 修正 D02 的 UC 编号和覆盖关系 | D02、§3.1 | 对应关系只保留 UC-02/UC-03；UC-12 覆盖归 D10，并注明 D02 只体现公开字段约束 |
| 2 | 修正 D04 编号冲突与创建重试 | D04 | 改为 `loop` 重试 + `alt` 冲突/可用两分支，明确「同一条记录只换号、不产生第二条」；同时补拾得者主动查询 |
| 3 | 补充 D06 审核人自审拒绝分支 | D06 | 新增 `alt 审核人 = 申请人 → 拒绝`，通过后才进入三分支 |
| 4 | 修正 D07 通知内容及并发交付处理 | D07 | 通知改为「交付已完成」；新增 `alt 并发冲突（409）`，不覆盖原交付记录 |
| 5 | 补充 D08 争议裁定后的处理 | D08 | 争议置「已裁定」+ 写 `CustodyEvent` + 通知相关申请人 |
| 6 | 明确 D09 双人审批 | D09 | 显式校验「审批人 ≠ 发起人」，同一人代批被拒 |
| 7 | 修正 D10 审计顺序 | D10 | 改为「先写审计 → 返回记录ID → 再返回材料」，审计失败不返回 |
| 8 | 修正 D11 多渠道通知 | D11 | 站内与外部并行；`loop` 按偏好渠道依次尝试，逐渠道记录成功/失败 |
| 9 | 完善 D12、D13 的异常处理 | D12、D13 | 已下架不可举报、误下架恢复；寻物已下架只读、线索敏感信息拦截 |
| 10 | 补充 D05 操作审计 | D05 | 登记、经手记录查看各写一条 `AuditLog` |

> 以上 10 项均已落在图上，不只是改图注。渲染校验仍需在导出 PNG 时重新跑一遍（13 张逐张确认 200），本轮改动后尚未重新渲染。

## 附录 渲染校验记录

> 下表是 2026-12-03 首次提交时的校验结果。2026-12-09 按评审意见修订 10 项后**尚未重新渲染**，导出 PNG 时需逐张复核（返回 200 即通过）。

| 图 | 渲染 | 图 | 渲染 |
|---|---|---|---|
| D01 | ✅ 200 | D08 | ✅ 200 |
| D02 | ✅ 200 | D09 | ✅ 200 |
| D03 | ✅ 200 | D10 | ✅ 200 |
| D04 | ✅ 200 | D11 | ✅ 200 |
| D05 | ✅ 200 | D12 | ✅ 200 |
| D06 | ✅ 200 | D13 | ✅ 200 |
| D07 | ✅ 200 | — | — |
