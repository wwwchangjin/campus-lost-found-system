# 校园失物招领与暂存认领系统——数据库设计（ER 草稿）

**课程阶段：** 第 14 周 · 概要设计
**文档版本：** v0.1 草稿（未评审；已按 API v0.2 §1.8 对齐英文枚举）
**编写日期：** 2026-12-17
**负责角色：** D · 数据库设计（ER 图、表结构、主外键与关联）
**依据：** `docs/srs-v3.0.md`（FR-01～FR-25）、`docs/design-input-v0.1.md` §3、`models/class-diagram.drawio`（E-01～E-17）、`docs/uml-modeling-conventions.md`、`docs/api-design.md` §1.3～1.4、§1.8（英文枚举）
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

---

## 1 范围

本设计覆盖 SRS 中 P0/M1 与 P2 预留能力的持久化结构，不包含：

- 认证凭据（IF-01 校园身份接入后另有账户映射，见 §8 TBD-01）
- 材料二进制（存对象存储，库内只存 `file_ref`）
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

E-01～E-17 全部有对应表；新增 5 张表（T-03、T-04、T-20、T-21、T-22）均无对应分析类，需在类图或约定中补记，避免追溯矩阵出现孤儿表。

---

## 3 ER 图

图源见 [`models/er-diagram.mmd`](../models/er-diagram.mmd)（Mermaid `erDiagram`，22 张表，主键/外键/唯一键直接标注在图上）。本文件不重复内嵌，避免出现两份图源。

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
| type / description / file_ref / submitted_at | — | NOT NULL / NULL / NULL / NOT NULL |

```sql
CHECK (claim_application_id IS NOT NULL OR custody_record_id IS NOT NULL)
```

现场核验无申请时挂 `custody_record_id`；最终归属见 §8 TBD-02。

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

---

## 5 关系与基数（对照类图 18 条关联 + API 新增 2 条）

| 类图 | 左 | 右 | 实现方式 |
|---|---|---|---|
| E1 | UserAccount 0..* | Role 1..* | `user_account_role` 关联表 |
| E2 | UserAccount 1 | LostItemPost 0..* | `lost_item_post.publisher_id` |
| E3 | UserAccount 1 | FoundItemPost 0..* | `found_item_post.publisher_id` |
| E4 | LostItemPost 1 | ItemTip 0..* | `item_tip.lost_item_post_id` |
| E5 | FoundItemPost 0..1 | CustodyRecord 0..1 | `custody_record.found_item_post_id` UNIQUE NULL |
| E6 | StorageLocation 0..1 | CustodyRecord 0..* | `custody_record.storage_location_id` |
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

> E17 的 `event_id` 指向「业务事件」而非 `claim_application`，因此不建外键；通知也服务于交付、争议等事件。

---

## 6 状态枚举（PG `varchar + CHECK`，不用原生 enum）

选择 `varchar` 而非 `enum` 的原因：Flyway 迁移新增枚举值不需要 `ALTER TYPE`，回滚更安全。

**英文取值以 `docs/api-design.md` §1.8 为准**（该表声明「英文枚举暂以本表为准」）。ER、API、类图如后续统一调整命名，三处同步修改。

| 枚举 | 取值（英） | 对应 |
|---|---|---|
| `custody_status` | `IN_STORAGE`、`DISPUTED`、`CLAIMED`、`DISPOSED` | S01 已入库 / 争议待复核 / 已领取 / 已处置 |
| `claim_status` | `PENDING`、`NEED_MORE`、`APPROVED`、`REJECTED`、`EXPIRED` | S02 待审核 / 需补充 / 通过 / 不通过 / 已失效 |
| `publication_status` | `PUBLISHED`、`PENDING_VERIFY`、`TAKEN_DOWN` | S03 已发布 / 待核实 / 已下架 |
| `search_status` | `SEARCHING`、`FOUND`、`CLOSED`、`TAKEN_DOWN` | 状态说明 §3.4 L1～L6 |
| `dispute_status` | `OPEN`、`RESOLVED` | §3.5 D1～D4；`MAINTAIN` 后仍为 `OPEN` |
| `dispute_resolution` | `MAINTAIN`、`REJECT_ALL`、`APPROVE_ONE` | API #20（动作值，非存储状态） |
| `review_decision` | `APPROVE`、`REJECT`、`NEED_MORE` | API #26 审核决定 |
| `delivery_status` | `PENDING`、`SENT`、`FAILED`、`RETRYING` | API §1.8；站内已读用 `read_at` 另记 |
| `notification_channel` | `IN_APP`、`EMAIL`、`SMS`、`WECHAT` | API §1.8 |
| `disposition_status` | `PENDING_APPROVAL`、`DISPOSED`、`REJECTED` | API #28/#29 处置申请状态 |
| `report_status` | `PENDING`、`TAKEN_DOWN`、`REJECTED` | API §1.8 举报/核查状态 |
| `storage_verification_status` | `PENDING`、`VERIFIED` | API §3.11 暂存点核实状态 |
| `item_tip_status` | `NEW`（API #10 返回）；其余取值待确认 | 类图未给取值 |
| `account_status` | 待确认（API 未定义英文取值） | 类图未给取值 |

状态值必须与状态图 S01/S02/S03 的 `CustodyStatus`、`ClaimStatus`、`PublicationStatus` 逐一对应；API 返回的 `custody.state` 另有展示派生值 `NOT_RECEIVED`（未确认接收），不落库。

---

## 7 事务与并发

| 场景 | 做法 |
|---|---|
| 登记编号冲突 | 唯一约束 + 服务端重试 ≤3 次；失败整体回滚，不写成功回执与经手 |
| 交付 | `UPDATE custody_record SET status='CLAIMED', version=version+1 WHERE record_id=? AND status='IN_STORAGE' AND version=?`；影响行数 0 即 409 |
| 发起争议 / 处置 | 同法条件更新 + 行锁 `SELECT ... FOR UPDATE` |
| 审核决定 | `claim_review` 追加 + 条件更新申请状态；重复决定返回 409 |
| 幂等 | `idempotency_key` 主键 `(idem_key, endpoint)`，重复请求回放原响应 |
| 审计 | 与业务写入同一事务；失败则整体回滚（API §1.3 的 503） |

---

## 8 待确认事项

| 编号 | 问题 | 影响 | 临时处理 |
|---|---|---|---|
| TBD-01 | 校园身份映射字段与认证来源（TBC-01） | `user_account` 可能需加 `external_subject` | 先只留 `campus_identity_key` |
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

**已解决**：角色变更前后值改由 `audit_log.detail`（jsonb）承载，不再单开 `role_change_log`；若架构评审要求强类型，再拆表。
