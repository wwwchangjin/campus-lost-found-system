# 校园失物招领与暂存认领系统——数据库设计（ER 联审稿）

**课程阶段：** 概要设计与详细设计衔接
**文档版本：** v1.0（基于 main@70adab4、API v1.2 与 D04/D07 v1.3，待评审）
**编写日期：** 2026-12-17
**负责角色：** D · 数据库设计（ER 图、表结构、主外键与关联）
**依据：** `docs/requirements/srs-v3.0.md`（FR-01～FR-25）、`docs/design/design-input-v0.1.md` §3、`models/class/class-diagram.drawio`（E-01～E-17）、`docs/process/uml-modeling-conventions.md`、`docs/design/api-design.md` §1.3～1.4、§1.8（英文枚举）
**目标库：** PostgreSQL 17 · Flyway 迁移

[47 个接口的字段映射、迁移与验收](database-alignment.md) · [架构事务边界](architecture-design.md) · [ADR-0001](adr/0001-modular-monolith.md)

---

## 0 设计说明

### 0.1 映射原则

1. **一个分析类对应一张主表**，类名与 E 编号保持不变（见 §2）。只有多值属性和多对多关联拆成关联表。
2. **按业务事实建表**：状态与历史分开。`CustodyRecord` 存当前状态，`CustodyEvent` 存经手历史；`AuditLog` 只追加，不允许更新或删除。
3. **能由事实派生的状态不落冗余列**：不设「待接收」状态，未接收 = 不存在 `CustodyRecord`（与状态图 S01 一致）。
4. **并发守卫靠约束而非代码自觉**：唯一约束 + `version` 列 + `WHERE status = ...` 条件更新。
5. **时间统一 `timestamptz`，UTC 存储**（API §1.1）；**英文枚举取值以 API §1.8 为准**（见 §6）。
6. **实体主键采用 UUID，关联与幂等记录可用复合键**，业务编号（`registration_no`、`application_no`）单独建唯一索引，不兼任主键，登记号作废后也不得复用。

### 0.2 与类图的差异（需类图负责人确认）

| 差异 | 原因 |
|---|---|
| `LostItemPost`、`FoundItemPost` 增加 `publisher_id` 外键 | 类图仅有 E2/E3 关联线，属性表未写发布人，但加载与鉴权必须有 |
| 两张信息表增加 `previous_status` | 状态图 S03 P5「恢复回下架前状态」需要落值，否则无法还原 |
| `ClaimApplication`、`CustodyRecord` 增加 `version` | 交付、争议、处置需串行复查（API §1.4） |
| `Notification` 增加 `template_code`、`attempt_count`、`sent_at` | 设计输入要求「含模板、状态、次数、回执及时间」 |
| `OwnershipEvidence` 增加可空的 `custody_record_id` | X06 现场核验无申请的场景，暂按可空外键预留 |
| `ItemDispositionRecord` 增加 `status` | 与 API #28/#29 的 `PENDING_APPROVAL / DISPOSED / REJECTED` 对齐 |
| `ContentReport` 增加 `status` | 与 API §1.8 `ReportStatus` 对齐；`resolution` 保留细节说明 |
| `AuditLog` 增加 `detail: jsonb` | API #40 返回 `detail?`，承载角色变更前后值、理由等（设计输入 §3） |
| 新增 `moderation_record` | API #37「管理员直接核查/下架」的 `moderationId`；巡查不伪造举报单 |
| `UserAccount` 增加 `display_name: varchar NULL` | API #1/#3/#38 返回 `displayName`；姓名是否必需见 SRS TBC-01（见 §8 TBD-01） |
| `StorageLocation` 增加 `accepts_storage`、`contacts` | API #6/#42 返回/接收 `acceptsStorage`、`contacts`；设计输入 §4 要求排除不接收暂存的岗位（BR-05-1） |
| `CustodyRecord` 增加 `storage_place: varchar NULL` | API #14/#16 的 `storagePlace`；设计输入 §3「库位仅内部」 |
| `OwnershipEvidence.file_ref` 改为 `file_id FK UNIQUE NULL` | 对接 API #45 `POST /files` 返回的 `fileId`，`file_ref` 无法表达用途/属主/状态 |
| `ClaimDispute` 增加 `resolution_code` | API #20 返回 `resolution: MAINTAIN / REJECT_ALL / APPROVE_ONE`，自由文本 `resolution` 之外落枚举值 |
| 新增 `file_object`、`post_image`、`claim_dispute_claim` | 文件元数据（API #45～#47）、公开配图落点、争议涉及申请（API #18 `claimIds[]`） |

---

## 1 范围

本设计覆盖 SRS 中 P0/M1 与 P2 预留能力的持久化结构，不包含：

- 认证凭据（IF-01 校园身份接入后另有账户映射，见 §8 TBD-01）
- 材料二进制（存对象存储，库内只存 `file_object` 引用）
- 归档与分区策略（TBC-10 保留期未定）

---

## 2 表清单

| 编号 | 表名 | 来源 | 说明 |
|---|---|---|---|
| T-01 | `user_account` | E-01 | 账户，一校园身份一账户 |
| T-02 | `role` | E-02 | 角色 |
| T-03 | `user_account_role` | E-01↔E-02 | 账户角色关联（新增） |
| T-04 | `role_permission` | E-02 | 权限项（新增，拆多值属性） |
| T-05 | `storage_location` | E-05 | 暂存点 |
| T-06 | `lost_item_post` | E-03 | 寻物信息 |
| T-07 | `found_item_post` | E-04 | 招领信息 |
| T-08 | `custody_record` | E-06 | 暂存登记（实物状态源） |
| T-09 | `custody_event` | E-11 | 经手记录（只追加） |
| T-10 | `claim_application` | E-07 | 认领申请 |
| T-11 | `ownership_evidence` | E-08 | 归属证据 |
| T-12 | `claim_review` | E-09 | 审核记录 |
| T-13 | `handover_record` | E-10 | 交付记录 |
| T-14 | `claim_dispute` | E-12 | 认领争议 |
| T-15 | `item_disposition_record` | E-13 | 逾期处置 |
| T-16 | `notification` | E-14 | 通知（按渠道一条） |
| T-17 | `item_tip` | E-15 | 物品线索 |
| T-18 | `content_report` | E-16 | 举报与处置 |
| T-19 | `audit_log` | E-17 | 审计日志（只追加） |
| T-20 | `idempotency_key` | API §1.4 | 幂等记录（新增） |
| T-21 | `notification_outbox` | 技术选型 §2 | 外部投递待办（新增，建议） |
| T-22 | `moderation_record` | API #37 | 管理员核查/下架/恢复记录（新增，不伪造举报单） |
| T-23 | `file_object` | API #45～#47 | 文件元数据（新增；公开图/证明材料统一，二进制在对象存储） |
| T-24 | `post_image` | API #8/#10/#12 | 帖子及线索配图关联（新增） |
| T-25 | `claim_dispute_claim` | API #18/#20 | 争议涉及申请关联（新增，多对多） |

E-01～E-17 全部有对应表；新增 8 张表（T-03、T-04、T-20～T-25）均无对应分析类，需在类图或约定中补记，避免追溯矩阵出现孤儿表。

---

## 3 ER 图

图源见 [`models/data/er-diagram.mmd`](../../models/data/er-diagram.mmd)（Mermaid `erDiagram`，25 张表，单列键见图，复合外键和部分唯一索引见下文）。本文件不重复内嵌，避免出现两份图源。

> 渲染方式：粘贴到 mermaid.live 预览，或使用 IDE 的 Mermaid 插件打开 `.mmd` 文件。

---

## 4 关键表结构

### 4.1 `custody_record`（实物状态唯一来源）

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| record_id | uuid | PK | |
| registration_no | varchar(32) | NOT NULL, UNIQUE | 全局唯一，不可修改、不可复用（BR-07-1） |
| found_item_post_id | uuid | FK → found_item_post, UNIQUE, NULL | 现场登记可无招领信息 |
| storage_location_id | uuid | FK → storage_location, NOT NULL | |
| storage_place | varchar(64) | NULL | 内部库位（仅 R3/R4 内部读取，不进入公开投影；API #5 不返回） |
| registrar_note / private_features | text | NULL | 登记备注和核验特征，仅内部 |
| found_at / found_location | timestamptz / varchar | NULL | 现场登记快照，不覆盖原帖 |
| category | item_category | NOT NULL | |
| received_at | timestamptz | NOT NULL | 接收登记时刻，必然存在 |
| registrar_id | uuid | FK → user_account, NOT NULL | |
| status | custody_status | NOT NULL | 已入库 / 争议待复核 / 已领取 / 已处置 |
| version | integer | NOT NULL DEFAULT 0 | 交付、争议、处置条件更新 |

**约束与索引**

- `UNIQUE (found_item_post_id)`：一条招领信息最多对应一条暂存登记（E5 两端 0..1）
- `CREATE INDEX ix_custody_status_loc ON custody_record (storage_location_id, status)`：库存查询
- 编号冲突由服务端重试（≤3 次，TBC-12），库侧只保证唯一

### 4.2 `claim_application`

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| application_id | uuid | PK | |
| application_no | varchar(32) | NOT NULL, UNIQUE | |
| custody_record_id | uuid | FK, NOT NULL | |
| applicant_id | uuid | FK, NOT NULL | |
| ownership_description | text | NOT NULL | 认领说明，限制读取 |
| status | claim_status | NOT NULL | 待审核 / 需补充 / 通过 / 不通过 / 已失效 |
| submitted_at | timestamptz | NOT NULL | |
| version | integer | NOT NULL DEFAULT 0 | |

**部分唯一索引**（同一人同一物最多一条进行中申请）

```sql
CREATE UNIQUE INDEX ux_claim_in_progress
  ON claim_application (custody_record_id, applicant_id)
  WHERE status IN ('PENDING', 'NEED_MORE');
```

### 4.3 `handover_record`（防重复交付的硬约束）

| 字段 | 类型 | 约束 |
|---|---|---|
| handover_id | uuid | PK |
| custody_record_id | uuid | FK, NOT NULL, **UNIQUE** |
| claim_application_id | uuid | FK, **UNIQUE**, NULL（现场交付无申请） |
| handled_by | uuid | FK, NOT NULL |
| handed_over_at | timestamptz | NOT NULL |
| verification_method | varchar(32) | NOT NULL |
| recipient_checked | boolean | NULL，未传不推断为真，显式 false 拒绝交付 |
| second_confirm | boolean | NOT NULL CHECK (second_confirm IS TRUE) |
| note | text | NULL，仅经手人员按权限读取 |

`UNIQUE (custody_record_id)` 使「一件物品最多一次有效交付」在库层成立；应用仍需按 §7 锁定登记并复查。申请表加 `UNIQUE(application_id, custody_record_id)`，交付表以 `(claim_application_id, custody_record_id)` 复合外键引用，防止跨物品交付。

### 4.4 `notification`

| 字段 | 类型 | 约束 |
|---|---|---|
| notification_id | uuid | PK |
| recipient_id | uuid | FK, NOT NULL |
| event_id | uuid | NOT NULL，逻辑事件键 |
| event_type | notification_event_type | NOT NULL |
| channel | notification_channel | NOT NULL |
| delivery_status | delivery_status | NOT NULL |
| template_code | varchar(32) | NOT NULL |
| attempt_count | smallint | NOT NULL DEFAULT 0 |
| receipt_id | varchar(64) | NULL |
| read_at | timestamptz | NULL（仅站内） |
| created_at / sent_at | timestamptz | NOT NULL / NULL |

`UNIQUE (event_id, recipient_id, channel)`：同一事件同一接收人同一渠道只有一条，重试只更新状态。

### 4.5 `ownership_evidence`（X06 未定的地方）

| 字段 | 类型 | 约束 |
|---|---|---|
| evidence_id | uuid | PK |
| claim_application_id | uuid | FK, NULL |
| custody_record_id | uuid | FK, NULL |
| file_id | uuid | FK → file_object, **UNIQUE**, NULL，文字证据可为空；对接 API #25 的 `fileId` |
| type | evidence_type | NOT NULL |
| description | text | NULL |
| submitted_at | timestamptz | NOT NULL |

```sql
CHECK (num_nonnulls(claim_application_id, custody_record_id) = 1)
```

现场核验无申请时挂 `custody_record_id`；最终归属见 §8 TBD-02。`file_ref` 已改为 `file_id` 外键（原字符串无法表达用途、属主和存储状态，见 §4.9）。

### 4.6 多态引用（无外键）

`content_report` 与 `audit_log` 采用 `target_type + target_id`：

- `target_type ∈ {LOST_POST, FOUND_POST, CLAIM_APPLICATION, CUSTODY_RECORD, ACCOUNT, ROLE, EVIDENCE}`
- 不建外键，完整性由写入端保证；删除一律软删或不删，避免悬空引用
- 若评审要求强一致，可改为每类一张关联表，代价是查询需 UNION

### 4.7 `moderation_record`（管理员核查/下架/恢复记录）

对应 API #37 `moderationId` 与 #36 恢复操作；**巡查发现的问题直接记录在此表，不生成 `content_report`（不伪造举报单）**。

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| moderation_id | uuid | PK | API 返回的 `moderationId` |
| target_type | varchar | NOT NULL | `LOST_POST` / `FOUND_POST` |
| target_id | uuid | NOT NULL | 多态引用，无 FK |
| report_id | uuid | FK → content_report, **UNIQUE**, NULL | 来自举报处置时关联；巡查下架为 NULL |
| source | varchar | NOT NULL | `PATROL` / `REPORT_REVIEW` / `OTHER` |
| reason | text | NOT NULL | |
| operated_by | uuid | FK → user_account, NOT NULL | 下架操作人 |
| previous_status | varchar | NULL | 下架前可见性，恢复依据（S03 P5） |
| taken_down_at | timestamptz | NOT NULL | |
| restored_at | timestamptz | NULL | #36 恢复时间 |
| restored_by | uuid | FK → user_account, NULL | #36 恢复操作人 |

`UNIQUE (report_id)`：同一举报单最多对应一条核查记录；`report_id IS NULL` 表示管理员巡查直接下架。

`audit_log.detail`（jsonb）承载 API #40 的 `detail?` 字段：角色变更前后角色、理由、下架前后可见性等，供回查。

### 4.8 `storage_location`（接收范围与联系方式）

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| location_id | uuid | PK | |
| name | varchar(64) | NOT NULL | |
| address | varchar(255) | NOT NULL | |
| service_hours | text | NULL | 验收要求时段缺失时提示「服务时段待核实」（AC-03-5） |
| accepts_storage | boolean | NOT NULL DEFAULT true | API #6 返回 `acceptsStorage`；`false` 不进入移交候选（BR-05-1、AC-05-3） |
| contacts | varchar(255) | NULL | API #42 的 `contacts`；是否对外展示按 API 审核结果为准 |
| verification_status | storage_verification_status | NOT NULL DEFAULT 'PENDING' | 仅 API #44（R4）可置 `VERIFIED` |

### 4.9 `file_object` 与 `post_image`（文件与配图）

| 表 | 字段 | 类型 | 约束 / 说明 |
|---|---|---|---|
| `file_object` | file_id | uuid | PK；`POST /files` 返回的 `fileId` |
| `file_object` | owner_id | uuid | FK → user_account, NOT NULL |
| `file_object` | purpose | file_purpose | NOT NULL；`PUBLIC_IMAGE` / `EVIDENCE`（对应 API #45） |
| `file_object` | storage_key | varchar(255) | NOT NULL, UNIQUE；对象存储 key，不对外返回 |
| `file_object` | mime_type | varchar(64) | NOT NULL |
| `file_object` | size_bytes | bigint | NOT NULL；≤10 MB 由服务端校验 |
| `file_object` | status | file_status | NOT NULL；`ACTIVE` / `DELETED`（软删除，API #47 仅未关联文件可删） |
| `file_object` | created_at / deleted_at | timestamptz | NOT NULL / NULL |
| `post_image` | image_id | uuid | PK |
| `post_image` | file_id | uuid | FK → file_object, **UNIQUE**, NOT NULL |
| `post_image` | target_type | varchar(16) | NOT NULL；`LOST_POST` / `FOUND_POST` / `ITEM_TIP`（CHECK；多态 target，无 FK） |
| `post_image` | target_id | uuid | NOT NULL |
| `post_image` | sort_order | int | NOT NULL DEFAULT 0 |
| `post_image` | created_at | timestamptz | NOT NULL |

- `PUBLIC_IMAGE` 与 `EVIDENCE` 仅由 `purpose` 区分，物理分桶按用途；证明材料访问经 API #46 服务端代理逐次审计。
- 线索图片继承 #11 的权限，禁止经 #46 匿名读取。帖子图片入公开投影前需关联信息已公开（API #46）；`ownership_evidence.file_id` 与 `post_image.file_id` 均引用 `file_object`。

### 4.10 `claim_dispute` 涉及申请与裁定枚举

| 表 | 字段 | 类型 | 约束 / 说明 |
|---|---|---|---|
| `claim_dispute_claim` | dispute_id | uuid | PK, FK → claim_dispute |
| `claim_dispute_claim` | claim_application_id | uuid | PK, FK → claim_application |
| `claim_dispute_claim` | linked_at | timestamptz | NOT NULL DEFAULT now() |
| `claim_dispute` | resolution_code | dispute_resolution | NULL；`MAINTAIN` / `REJECT_ALL` / `APPROVE_ONE`（API #20） |
| `claim_dispute` | resolution | text | NULL；裁定说明自由文本 |
| `claim_dispute` | resolved_at | timestamptz | NULL；仅 `status='RESOLVED'` 时非空 |

`CLAIM_DISPUTE_CLAIM` 联合主键 `(dispute_id, claim_application_id)`；`MAINTAIN` 时 `status` 仍为 `OPEN`、`resolved_at` 为空，`resolution_code='MAINTAIN'` 记录维持说明。

---

### 4.11 补充字段与关联约束

除另有标注外，ER 图中实体 ID 为 uuid 主键，外键默认禁止级联删除。created_at、updated_at 在含这些列的表中均非空，由服务端维护。历史记录只追加。以下列与图源同名。

| 表 | 字段及存储规则 |
|---|---|
| user_account | notification_channels jsonb NULL，#32 按渠道保存布尔偏好，仅接受契约键，缺省不推定外部同意。R3 本点范围由授权模块提供，缺少有效点位映射时拒绝操作，映射来源待联审 |
| lost_item_post | contact_visibility varchar NULL，缺省隐藏。version int NOT NULL DEFAULT 0，仅 #5 本人详情返回版本供 #9 使用，修改、下架及恢复均递增 |
| found_item_post | category varchar NOT NULL，分类与登记共用词表。private_features text NULL，禁止公开 |
| item_tip | lost_item_post_id、submitted_by 分别引用帖子和账户，status varchar NOT NULL DEFAULT 'NEW'。配图按 target_type、target_id、sort_order 查询 |
| claim_review | reviewed_version int NOT NULL，记录审核前的申请版本。UNIQUE(claim_application_id, reviewed_version) 限制每轮一个决定 |
| claim_dispute | reason text NOT NULL，description text NULL。selected_claim_id uuid 仅 APPROVE_ONE 时必填。复合外键 (dispute_id, selected_claim_id) 引用 claim_dispute_claim 主键，创建时先写争议再写范围，裁定时才选择 |
| item_disposition_record | initiated_at timestamptz NOT NULL，reason text NULL 为审批理由。审批前 approver_id、processed_at 为空，审批后均非空，approver_id 不得等于 initiator_id |
| idempotency_key | actor_id uuid NOT NULL 引用账户，target_key varchar NOT NULL，request_hash varchar(64) NOT NULL。result_id uuid、response_status int、response_body jsonb 仅事务内占位时可空，提交前填齐。expires_at timestamptz 在期限未定时允许为空 |
| notification_outbox | 可选，notification_id uuid NOT NULL UNIQUE 引用 notification，attempts int NOT NULL DEFAULT 0，next_attempt_at timestamptz 非空，last_error text NULL 只保留脱敏摘要 |

### 4.12 检索索引建议

```sql
CREATE INDEX ix_lost_search ON lost_item_post (search_status, category, lost_at DESC, post_id);
CREATE INDEX ix_found_search ON found_item_post (publication_status, category, found_at DESC, post_id);
CREATE INDEX ix_image_target ON post_image (target_type, target_id, sort_order);
CREATE INDEX ix_event_history ON custody_event (custody_record_id, occurred_at, event_id);
CREATE INDEX ix_claim_guard ON claim_application (custody_record_id, status);
CREATE INDEX ix_dispute_guard ON claim_dispute (custody_record_id) WHERE status = 'OPEN';
CREATE INDEX ix_notification_inbox ON notification (recipient_id, created_at DESC);
```

地点、描述的包含查询须用合成数据检查执行计划，以上 B-tree 仅支持相应前缀过滤与排序。关键词只查公开列。

## 5 关系与基数

| 类图 | 左 | 右 | 实现方式 |
|---|---|---|---|
| E1 | UserAccount 0..* | Role 1..* | `user_account_role` 关联表 |
| E2 | UserAccount 1 | LostItemPost 0..* | `lost_item_post.publisher_id` |
| E3 | UserAccount 1 | FoundItemPost 0..* | `found_item_post.publisher_id` |
| E4 | LostItemPost 1 | ItemTip 0..* | `item_tip.lost_item_post_id` |
| E5 | FoundItemPost 0..1 | CustodyRecord 0..1 | `custody_record.found_item_post_id` UNIQUE NULL |
| E6 | StorageLocation 1 | CustodyRecord 0..* | `custody_record.storage_location_id` NOT NULL（API #14 必填） |
| E7 | CustodyRecord 1 | ClaimApplication 0..* | `claim_application.custody_record_id` |
| E8 | ClaimApplication 0..1 | OwnershipEvidence 0..* | `ownership_evidence.claim_application_id` |
| 新增 | CustodyRecord 0..1 | OwnershipEvidence 0..* | 与 E8 二选一，见 §4.5 |
| E9 | ClaimApplication 1 | ClaimReview 0..* | `claim_review.claim_application_id` |
| E10 | ClaimApplication 0..1 | HandoverRecord 0..1 | `handover_record.claim_application_id` UNIQUE NULL |
| E11 | CustodyRecord 1 | HandoverRecord 0..1 | `handover_record.custody_record_id` UNIQUE |
| E12 | CustodyRecord 1 | CustodyEvent 0..* | `custody_event.custody_record_id` |
| E13 | CustodyRecord 1 | ClaimDispute 0..* | `claim_dispute.custody_record_id` |
| E14 | CustodyRecord 1 | ItemDispositionRecord 0..* | `item_disposition_record.custody_record_id` |
| E15 | FoundItemPost 0..1 | ContentReport 0..* | 多态 target，无 FK |
| E16 | LostItemPost 0..1 | ContentReport 0..* | 多态 target，无 FK |
| E17 | ClaimApplication 0..1 | Notification 0..* | `notification.event_id`（逻辑键） |
| E18 | UserAccount 0..1 | AuditLog 0..* | `audit_log.actor_id` NULL |
| 新增 | UserAccount 1 | ModerationRecord 0..* | `moderation_record.operated_by`（`restored_by` 同一关系） |
| 新增 | ContentReport 0..1 | ModerationRecord 0..1 | `moderation_record.report_id` UNIQUE NULL |
| 新增 | UserAccount 1 | FileObject 0..* | `file_object.owner_id` |
| 新增 | FileObject 0..1 | OwnershipEvidence 0..1 | `ownership_evidence.file_id` UNIQUE NULL（文字证据可为空） |
| 新增 | FileObject 1 | PostImage 0..1 | `post_image.file_id` UNIQUE（公开配图；`target_type + target_id` 多态指向信息，无 FK） |
| 新增 | ClaimDispute 1 | ClaimDisputeClaim 0..* | `claim_dispute_claim.dispute_id` |
| 新增 | ClaimApplication 1 | ClaimDisputeClaim 0..* | `claim_dispute_claim.claim_application_id` |

> E17 的 `event_id` 指向「业务事件」而非 `claim_application`，因此不建外键；通知也服务于交付、争议等事件。

---

## 6 状态枚举（PG `varchar + CHECK`，不用原生 enum）

选择 `varchar` 而非 `enum` 的原因：Flyway 迁移新增枚举值不需要 `ALTER TYPE`，回滚更安全。

**英文取值以 `docs/design/api-design.md` §1.8 为准**（该表声明「英文枚举暂以本表为准」）。ER、API、类图如后续统一调整命名，三处同步修改。

| 枚举 | 取值（英） | 对应 |
|---|---|---|
| `custody_status` | `IN_STORAGE`、`DISPUTED`、`CLAIMED`、`DISPOSED` | S01 已入库 / 争议待复核 / 已领取 / 已处置 |
| `claim_status` | `PENDING`、`NEED_MORE`、`APPROVED`、`REJECTED`、`EXPIRED` | S02 待审核 / 需补充 / 通过 / 不通过 / 已失效 |
| `publication_status` | `PUBLISHED`、`PENDING_VERIFY`、`TAKEN_DOWN` | S03 已发布 / 待核实 / 已下架 |
| `search_status` | `SEARCHING`、`FOUND`、`CLOSED`、`TAKEN_DOWN` | 状态说明 §3.4 L1～L6 |
| `dispute_status` | `OPEN`、`RESOLVED` | §3.5 D1～D4；`MAINTAIN` 后仍为 `OPEN` |
| `dispute_resolution` | `MAINTAIN`、`REJECT_ALL`、`APPROVE_ONE` | API #20；落 `claim_dispute.resolution_code`，与 `status` 独立 |
| `review_decision` | `APPROVE`、`REJECT`、`NEED_MORE` | API #26 审核决定 |
| `delivery_status` | `PENDING`、`SENT`、`FAILED`、`RETRYING` | API §1.8；站内已读用 `read_at` 另记 |
| `notification_channel` | `IN_APP`、`EMAIL`、`SMS`、`WECHAT` | API §1.8 |
| `disposition_status` | `PENDING_APPROVAL`、`DISPOSED`、`REJECTED` | API #28/#29 处置申请状态 |
| `report_status` | `PENDING`、`TAKEN_DOWN`、`REJECTED` | API §1.8 举报/核查状态 |
| `storage_verification_status` | `PENDING`、`VERIFIED` | API §3.11 暂存点核实状态 |
| `file_purpose` | `PUBLIC_IMAGE`、`EVIDENCE` | API #45 `purpose` |
| `file_status` | `ACTIVE`、`DELETED` | API #47 删除（软删）；`DELETED` 不可再取内容 |
| `item_tip_status` | `NEW`（API #10 返回）；其余取值待确认 | 类图未给取值 |
| `account_status` | 待确认（API 未定义英文取值） | 类图未给取值 |

状态值必须与状态图 S01/S02/S03 的 `CustodyStatus`、`ClaimStatus`、`PublicationStatus` 逐一对应；API 返回的 `custody.state` 另有展示派生值 `NOT_RECEIVED`（未确认接收），不落库。

**CHECK 约束（由数据库层保证，不依赖应用先查后写）**

```sql
-- 多态引用目标类型
CHECK (content_report.target_type IN ('LOST_POST', 'FOUND_POST'))
CHECK (moderation_record.target_type IN ('LOST_POST', 'FOUND_POST'))
CHECK (post_image.target_type IN ('LOST_POST', 'FOUND_POST', 'ITEM_TIP'))
CHECK (moderation_record.source IN ('PATROL', 'REPORT_REVIEW', 'OTHER'))

-- 争议状态与裁定时间/动作
CHECK ((claim_dispute.status = 'RESOLVED') = (claim_dispute.resolved_at IS NOT NULL))
CHECK (claim_dispute.resolution_code IN ('MAINTAIN', 'REJECT_ALL', 'APPROVE_ONE'))

-- 多对多 / 复合主键
PRIMARY KEY (claim_dispute_claim.dispute_id, claim_dispute_claim.claim_application_id)

-- 人工操作审计必须有操作人（系统事件 action 以 SYSTEM_ 开头）
CHECK (audit_log.actor_id IS NOT NULL OR left(audit_log.action, 7) = 'SYSTEM_')

-- 证据：归属对象（claim 或 custody）恰好一个
CHECK (num_nonnulls(claim_application_id, custody_record_id) = 1)

-- 文件/配图关联唯一
UNIQUE (ownership_evidence.file_id)
UNIQUE (post_image.file_id)
UNIQUE (moderation_record.report_id)

-- 其余枚举列统一 varchar + CHECK (col IN (...))
-- custody_status / claim_status / publication_status / search_status / dispute_status /
-- review_decision / delivery_status / notification_channel / disposition_status / report_status /
-- storage_verification_status / file_purpose / file_status
```

---

## 7 事务与并发

### 7.1 幂等与恢复（HLD-02、03 联审方案）

适用 #14、#20、#21、#26、#29、#35。采用 PostgreSQL 17 READ COMMITTED，每次请求先检查当前授权。所有路径按幂等记录、登记、相关申请（按 ID 排序）、文件的顺序获取所需锁，禁止反向获取。人工核对和外部调用在事务外完成。

1. 主键为 (idem_key, endpoint)，endpoint 包含方法和路由模板。actor_id 来自已认证账户，target_key 为实际路径对象 ID，集合创建用固定集合名。request_hash 保存规范化请求体和影响行为的查询参数的 SHA-256 十六进制值，固定键序、保留数组顺序，区分空值与省略。#14 的点位和可选帖子参与摘要。
2. 在业务事务内用 INSERT ... ON CONFLICT DO NOTHING RETURNING 占位。未获得占位时，等待竞争事务结束后用下一条 SELECT ... FOR UPDATE 读取已提交结果。核对当前权限、操作者、目标和摘要，再决定是否回放，先于已领取等可变状态判断。无权访问时按接口拒绝，其他请求不一致返回 409 IDEMPOTENCY_CONFLICT，均不泄露原结果。
3. 首次执行在同一事务写入业务结果 ID（如登记或交付主键）、原 HTTP 状态及允许返回的 JSON 快照。结果字段未填齐则回滚。只在提交成功后发送响应。断线重试直接回放，禁止按当前可变状态重新拼装。失败回滚释放占位。提交结果不明时先用同键核实，禁止换键重做。
4. 到期策略待 TBC-10 联审。期限未确定前不自动清理。过期键禁止自动重新执行，保留去重依据并核对原业务记录。限制快照读取，禁止存储令牌和证明材料。

### 7.2 同一登记的串行复查

登记用 INSERT ... ON CONFLICT (registration_no) DO NOTHING RETURNING record_id，只对编号冲突换号，重试上限暂按 3 次。关联帖唯一冲突单独处理。登记、接收经手、审计和幂等结果一起提交，耗尽返回 409 NUMBER_RETRY_EXHAUSTED。无帖登记跳过拾得者回执。

创建申请、补证、审核、争议发起与复核、处置发起与审批、核验及交付均先锁对应登记，再读取最新关联状态。每条写路径都复查本点或本人权限，确认子记录属于该登记。

```sql
SELECT status, version FROM custody_record WHERE record_id = ? FOR UPDATE;
-- 仅 #21 在以下全部条件通过后执行
UPDATE custody_record SET status = 'CLAIMED', version = version + 1, updated_at = now()
 WHERE record_id = ? AND status = 'IN_STORAGE' AND version = ?;
```

- **交付**。工作人员实际交接并二次确认后提交。锁内要求本点 R3、已入库、同一申请已通过或有效现场核验、无未结争议、无其他阻塞申请、secondConfirm=true。核验通过本身不改库存。仅更新一行才写交付、经手与审计。竞争失败或交付唯一冲突回滚并返回 409 HANDOVER_CONFLICT，已领取后另发新请求返回 409 ALREADY_CLAIMED。结果不明先核对原交付，数据库回滚无法撤销线下交接。
- **审核**。禁止自审。#26 必填审核页读取的 ClaimDetail.version，缺失返回 422 VALIDATION_FAILED。先按 §7.1 处理同键回放。新请求锁定登记后复查申请，版本已变化返回 409 VERSION_CONFLICT，版本一致但本轮已有决定返回 409 REVIEW_DECIDED。仅下列更新成功一行时才按旧版本追加 claim_review 和审计，零行则重新判定冲突并回滚。三种决定均递增版本。NEED_MORE 仅在本人补证成功后转回 PENDING 并再次递增版本。
- **争议**。在锁内校验全部 claimIds 属于本登记，写关联并冻结。MAINTAIN 保持 OPEN、DISPUTED，结案时间为空。APPROVE_ONE 必须选范围内申请，REJECT_ALL 不选。裁定、相关申请版本和状态、经手与审计同事务写入，保留每次裁定历史于审计。未结争议始终阻断交付与处置。撤回不自动解冻。
- **处置**。R3 发起时记录规则版本和待审批事实。另一名 R4 审批时再查期限、规则和阻塞项。仅待审批可处理，通过才写 DISPOSED、版本、经手及审计，驳回保留库存状态。

```sql
UPDATE claim_application SET status = ?, version = version + 1, updated_at = now()
 WHERE application_id = ? AND custody_record_id = ? AND status = 'PENDING'
   AND version = ? RETURNING version;
```

### 7.3 其他事务边界

| 操作 | 约束 |
|---|---|
| 帖子维护与治理 | 锁目标，校验本人及版本，治理时在同事务记录原状态、可见性、相关举报结果与审计。缺原状态拒绝恢复 |
| 角色调整 | 锁 R4 角色行后重查管理员数量，拒绝撤销最后一个管理员，记录变更前后值与理由 |
| 文件关联和删除 | 两条路径均先锁 file_object，再查属主、用途、ACTIVE 与两张引用表。已引用删除返回 409 FILE_IN_USE，未引用软删同时设置 deleted_at，返回 204。已删除禁止读取及关联 |
| 审计与材料 | 必要审计失败返回 503 AUDIT_FAILED，业务整体回滚。每次证明预览、下载、Range 请求重新授权并提交访问审计后才代理读取 |
| 通知 | 业务成功提交后按开关独立处理。站内记录、外部待办与外部发送隔离，失败不改变原业务结果。按事件、接收人、渠道去重，重试前重查授权、偏好与适用状态 |

---

## 8 待确认事项

| 编号 | 问题 | 影响 | 临时处理 |
|---|---|---|---|
| TBD-01 | 校园身份映射与姓名采集（TBC-01） | API v1.2 要求 UserSession 包含 displayName，未采集时返回 null | 保留 campus_identity_key 和可空 display_name，身份源映射待确认 |
| TBD-02 | 现场核验无申请时证据/审核挂谁（X06） | `ownership_evidence`、`claim_review` 是否加 `custody_record_id` | 证据二选一，现场决定候选见联审记录 |
| TBD-03 | 权限存关联表还是数组 | `role_permission` 是否存在 | 暂按关联表设计 |
| TBD-04 | 举报与审计的多态引用是否要强一致 | 可能改为多张关联表 | 暂用 `target_type + target_id` |
| TBD-05 | 保留期与匿名化（TBC-10） | `audit_log`、`ownership_evidence` 字段与归档 | 暂不设分区与清理任务 |
| TBD-06 | `item_tip.status` 取值 | 枚举未定（API #10 仅给 `NEW`） | 先取 `NEW`，其余待确认 |
| TBD-07 | 是否引入 `notification_outbox` | 外部投递可靠性与重试 | 默认关闭，提交后独立处理 |
| TBD-08 | 申请唯一性范围 | 「进行中」是否含「需补充」 | 暂按两者都算进行中 |
| TBD-09 | `moderation_record` 未在类图对应（E-16 只覆盖举报） | 类图/建模约定需补记，或改为写入 `audit_log.detail` | 先按独立表设计，对应 API #37 `moderationId` |
| TBD-10 | 处置记录独立 `status` 与审批/执行拆分（设计输入「审批与执行拆分尚待确认」） | `item_disposition_record.status` 取值与迁移 | 暂按 API #28/#29 的 `PENDING_APPROVAL/DISPOSED/REJECTED` |
| TBD-11 | `audit_log.action` 的九类操作枚举 | 追溯与审计查询 | 暂用 `varchar`，待安全/架构负责人给清单 |
| TBD-12 | `storage_location.contacts` 是否对外展示、是否落库 | API #42 的 `contacts` 字段 | 先加可空列；若确认不需要则从 API 删除 |
| TBD-13 | 对象存储 key 规则、孤立文件清理与保留期（TBC-10） | `file_object` 生命周期与磁盘清理 | 先按 `status/deleted_at` 软删，清理任务待定 |

---

## 9 与设计输入的一致性检查

| 设计输入要求（§3） | 落实情况 |
|---|---|
| 一校园身份一账户 | `campus_identity_key` UNIQUE |
| 保存角色变更前后值、操作者、理由、时间 | `user_account_role.granted_at/granted_by` + `audit_log.detail`（含变更前后角色与理由，API #39/#40） |
| 不存原始认证凭据 | 无密码/令牌字段 |
| 公开描述与核验特征分离 | `public_description` / `private_features` 两列 |
| 恢复须能重建下架前状态 | `previous_status` |
| 招领与登记两端均 0..1 | `found_item_post_id` UNIQUE NULL |
| registrationNo 全局唯一、不可改 | UNIQUE + 应用层禁更新 |
| 一件登记对应零或多申请 | 外键在申请侧 |
| 同人同物最多一条进行中 | 部分唯一索引 |
| 每件至多一笔有效交付 | `handover_record.custody_record_id` UNIQUE |
| 通知按接收人及渠道分记录 | `UNIQUE(event_id, recipient_id, channel)` |
| 九类操作逐类留痕 | `audit_log.action` 需枚举化，见 §8 TBD-11 |
| 巡查不伪造举报单 | `moderation_record`（`report_id` 可空）记录直接核查/下架，不建 `content_report` |
| 不接收暂存的岗位排除在移交候选外 | `storage_location.accepts_storage = false` 被筛选排除 |
| 库位信息仅内部使用 | `custody_record.storage_place` 不进入公开投影（API #5） |
| 材料二进制不入库，证明材料逐次审计 | `file_object` 仅存元数据与 `storage_key`（purpose 区分），访问走 API #46 服务端代理 |
| 争议需说明涉及申请 | `claim_dispute_claim` 关联 `claim_application`（API #18/#20） |

**已解决**：角色变更前后值改由 `audit_log.detail`（jsonb）承载，不再单开 `role_change_log`；若架构评审要求强类型，再拆表。
