# 校园失物招领与暂存认领系统——数据库设计（ER 草稿）

**课程阶段：** 第 14 周 · 概要设计
**文档版本：** v0.1 草稿（未评审；已按 API v0.2 §1.8 对齐英文枚举）
**编写日期：** 2026-12-17
**负责角色：** D · 数据库设计（ER 图、表结构、主外键与关联）
**依据：** `docs/requirements/srs-v3.0.md`（FR-01～FR-25）、`docs/design/design-input-v0.1.md` §3、`models/class/class-diagram.drawio`（E-01～E-17）、`docs/process/uml-modeling-conventions.md`、`docs/design/api-design.md` §1.3～1.4、§1.8（英文枚举）
**目标库：** PostgreSQL 16 · Flyway 迁移

---

## 0 设计说明

### 0.1 映射原则

1. **一个分析类对应一张主表**，类名与 E 编号保持不变（见 §2）。只有多值属性和多对多关联拆成关联表。
2. **按业务事实建表**：状态与历史分开。`CustodyRecord` 存当前状态，`CustodyEvent` 存经手历史；`AuditLog` 只追加，不允许更新或删除。
3. **能由事实派生的状态不落冗余列**：不设「待接收」状态，未接收 = 不存在 `CustodyRecord`（与状态图 S01 一致）。
4. **并发守卫靠约束而非代码自觉**：唯一约束 + `version` 列 + `WHERE status = ...` 条件更新。
5. **时间统一 `timestamptz`，UTC 存储**（API §1.1）；**英文枚举取值以 API §1.8 为准**（见 §6）。
6. **主键统一 UUID**，业务编号（`registration_no`、`application_no`）单独建唯一索引，不兼任主键，便于编号作废后重建。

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
| `UserAccount` 增加 `display_name: varchar NULL` | API #1/#3/#38 返回 `name`；姓名是否必需见 SRS TBC-01（见 §8 TBD-01） |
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
| T-24 | `post_image` | API #8/#12 | 寻物/招领公开配图关联（新增） |
| T-25 | `claim_dispute_claim` | API #18/#20 | 争议涉及申请关联（新增，多对多） |

E-01～E-17 全部有对应表；新增 8 张表（T-03、T-04、T-20～T-25）均无对应分析类，需在类图或约定中补记，避免追溯矩阵出现孤儿表。

---

## 3 ER 图

图源见 [`models/data/er-diagram.mmd`](../../models/data/er-diagram.mmd)（Mermaid `erDiagram`，25 张表，主键/外键/唯一键直接标注在图上）。本文件不重复内嵌，避免出现两份图源。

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

`UNIQUE (custody_record_id)` 使「一件物品最多一次有效交付」在库层成立；并发第二笔直接 409，不需要应用层先查后写。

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
| file_id | uuid | FK → file_object, **UNIQUE**, NULL | 文字证据可为空；对接 API #25 的 `fileId` |
| type | evidence_type | NOT NULL |
| description | text | NULL |
| submitted_at | timestamptz | NOT NULL |

```sql
CHECK (claim_application_id IS NOT NULL OR custody_record_id IS NOT NULL)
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
| `file_object` | storage_key | varchar(255) | NOT NULL；对象存储 key，不对外返回 |
| `file_object` | mime_type | varchar(64) | NOT NULL |
| `file_object` | size_bytes | bigint | NOT NULL；≤10 MB 由服务端校验 |
| `file_object` | status | file_status | NOT NULL；`ACTIVE` / `DELETED`（软删除，API #47 仅未关联文件可删） |
| `file_object` | created_at / deleted_at | timestamptz | NOT NULL / NULL |
| `post_image` | image_id | uuid | PK |
| `post_image` | file_id | uuid | FK → file_object, **UNIQUE**, NOT NULL |
| `post_image` | target_type | varchar(16) | NOT NULL；`LOST_POST` / `FOUND_POST`（CHECK；多态 target，无 FK） |
| `post_image` | target_id | uuid | NOT NULL |
| `post_image` | sort_order | int | NOT NULL DEFAULT 0 |
| `post_image` | created_at | timestamptz | NOT NULL |

- `PUBLIC_IMAGE` 与 `EVIDENCE` 仅由 `purpose` 区分，物理分桶按用途；证明材料访问经 API #46 服务端代理逐次审计。
- 公开配图入公开投影前需关联信息已公开（API #46）；`ownership_evidence.file_id` 与 `post_image.file_id` 均引用 `file_object`。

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

## 5 关系与基数（对照类图 18 条关联 + API 新增 7 条）

| 类图 | 左 | 右 | 实现方式 |
|---|---|---|---|
| E1 | UserAccount 0..* | Role 1..* | `user_account_role` 关联表 |
| E2 | UserAccount 1 | LostItemPost 0..* | `lost_item_post.publisher_id` |
| E3 | UserAccount 1 | FoundItemPost 0..* | `found_item_post.publisher_id` |
| E4 | LostItemPost 1 | ItemTip 0..* | `item_tip.lost_item_post_id` |
| E5 | FoundItemPost 0..1 | CustodyRecord 0..1 | `custody_record.found_item_post_id` UNIQUE NULL |
| E6 | StorageLocation 1 | CustodyRecord 0..* | `custody_record.storage_location_id` NOT NULL（API #14 必填） |
| E7 | CustodyRecord 1 | ClaimApplication 0..* | `claim_application.custody_record_id` |
| E8 | ClaimApplication 1 | OwnershipEvidence 0..* | `ownership_evidence.claim_application_id` |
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
| 新增 | FileObject 0..1 | PostImage 0..1 | `post_image.file_id` UNIQUE（公开配图；`target_type + target_id` 多态指向信息，无 FK） |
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
CHECK (post_image.target_type IN ('LOST_POST', 'FOUND_POST'))
CHECK (moderation_record.source IN ('PATROL', 'REPORT_REVIEW', 'OTHER'))

-- 争议状态与裁定时间/动作
CHECK ((claim_dispute.status = 'RESOLVED') = (claim_dispute.resolved_at IS NOT NULL))
CHECK (claim_dispute.resolution_code IN ('MAINTAIN', 'REJECT_ALL', 'APPROVE_ONE'))

-- 多对多 / 复合主键
PRIMARY KEY (claim_dispute_claim.dispute_id, claim_dispute_claim.claim_application_id)

-- 人工操作审计必须有操作人（系统事件 action 以 SYSTEM_ 开头）
CHECK (audit_log.actor_id IS NOT NULL OR audit_log.action LIKE 'SYSTEM_%')

-- 证据：归属对象（claim 或 custody）至少一个
CHECK (ownership_evidence.claim_application_id IS NOT NULL OR ownership_evidence.custody_record_id IS NOT NULL)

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

| 场景 | 做法 |
|---|---|
| 登记编号冲突 | 唯一约束 + 服务端重试 ≤3 次；失败整体回滚，不写成功回执与经手 |
| 交付 | `UPDATE custody_record SET status='CLAIMED', version=version+1 WHERE record_id=? AND status='IN_STORAGE' AND version=?`；影响行数 0 即 409 |
| 发起争议 / 处置 | 同法条件更新 + 行锁 `SELECT ... FOR UPDATE` |
| 审核决定 | 先执行 `UPDATE claim_application SET status=?, version=version+1 WHERE application_id=? AND status IN ('PENDING','NEED_MORE')`，影响行数 0 即 409 `REVIEW_DECIDED`（并复查 `claim_review` 是否已有决定）；成功后再 `INSERT claim_review`，同一事务写审计。并发测试：两条审核并发提交，只允许一条成功，另一条返回 409 |
| 幂等 | 主键 `(idem_key, endpoint)`；`endpoint` 用路由模板（如 `/claims/{id}/review`），不计查询参数；`request_hash` 为 SHA-256 十六进制（`varchar(64)`）；`response_status/response_body` 在业务事务成功提交后写入，重复请求回放原响应；`expires_at` 到期后清理，保留时长待定 |
| 文件删除 | `DELETE /files/{id}`（API #47）仅当 `status='ACTIVE'` 且未被 `ownership_evidence.file_id`、`post_image.file_id` 引用时置 `DELETED` + `deleted_at`；已引用返回 409 |
| 审计 | 与业务写入同一事务；失败则整体回滚（API §1.3 的 503）；人工操作类 `actor_id` 必填，系统事件 `action` 以 `SYSTEM_` 开头 |

---

## 8 待确认事项

| 编号 | 问题 | 影响 | 临时处理 |
|---|---|---|---|
| TBD-01 | 校园身份映射字段与认证来源（TBC-01） | `user_account` 可能需加 `external_subject`；`display_name` 是否必填与匿名规则待 TBC-01 确认（API 返回 `name`，已加可空 `display_name`；若确认不收集姓名，需同步删除 API 的 `name` 字段） | 先留 `campus_identity_key` + 可空 `display_name` |
| TBD-02 | 现场核验无申请时证据/审核挂谁（X06） | `ownership_evidence`、`claim_review` 是否加 `custody_record_id` | 证据表先加可空 FK，审核表暂不加 |
| TBD-03 | 权限存关联表还是数组 | `role_permission` 是否存在 | 暂按关联表设计 |
| TBD-04 | 举报与审计的多态引用是否要强一致 | 可能改为多张关联表 | 暂用 `target_type + target_id` |
| TBD-05 | 保留期与匿名化（TBC-10） | `audit_log`、`ownership_evidence` 字段与归档 | 暂不设分区与清理任务 |
| TBD-06 | `item_tip.status` 取值 | 枚举未定（API #10 仅给 `NEW`） | 先取 `NEW`，其余待确认 |
| TBD-07 | 是否引入 `notification_outbox` | 外部投递可靠性与重试 | 建议保留，待架构评审 |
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
