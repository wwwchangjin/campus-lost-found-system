# 分析类 CRC 卡（17 个分析类）

**课程阶段：** 需求分析（第 13 周补交，第 15 周核对入库）
**版本：** v0.3（2026-12-22 按二轮评审补 E-06 协作对象）
**日期：** 2026-12-22
**提供人：** 孟圣雨（原稿整理）；职责/协作待类图负责人徐千顺核对，活动分支待宋新悦核对
**依据：** [类图源文件](class-diagram.drawio)、[类图 SVG](class-diagram.svg)、[建模约定](../../docs/process/uml-modeling-conventions.md)、[ER 设计](../../docs/design/er-design.md)、SRS v3.0

**原稿来源：** 第 13 周个人规约草稿 `docs/requirements-analysis-spec.md`（本地分支 `docs/requirements-analysis-spec`，提交 `2a0f6a0`）中的 CRC 表；该稿未合并。本文件按其 17 张卡恢复，并按 `docs/design/er-design.md` 与类图对字段做了同步性补充（不改职责与协作关系，详见 §3）。

---

## 1 CRC 卡

| 编号 | 类（中文） | 职责（一句话） | 协作对象 | 关键属性（分析级） | 关联需求 |
|---|---|---|---|---|---|
| E-01 | `UserAccount` 用户账户 | 表示系统账户，绑定校园身份与角色 | `Role`、`CustodyRecord`(登记人)、`ClaimApplication`(申请人)、`AuditLog`(操作人) | `accountId`、`campusIdentityKey`、`displayName`（TBC-01）、`status`、`createdAt` | FR-23、FR-18、FR-11 |
| E-02 | `Role` 角色与权限 | 表示角色及其权限集合，供服务端鉴权 | `UserAccount` | `roleId`、`name`、`permissions`（拆 `role_permission`） | FR-23、FR-02 |
| E-03 | `LostItemPost` 寻物信息 | 记录寻物启事与寻找进度 | `ItemTip`、`UserAccount`、`AuditLog` | `postId`、`category`、`lostAt`、`lostLocation`、`description`、`searchStatus`、`previousStatus` | FR-01、FR-16、FR-17、FR-22 |
| E-04 | `FoundItemPost` 招领信息 | 维护公开描述与非公开特征，管公开可见性 | `CustodyRecord`(0..1)、`ContentReport`、`AuditLog` | `postId`、`foundAt`、`foundLocation`、`publicDescription`、`privateFeatures`、`publicationStatus`、`previousStatus` | FR-02、FR-03、FR-04、FR-06、FR-12、FR-22 |
| E-05 | `StorageLocation` 暂存点 | 表示接收/保管/交付实物的地点、时段与接收范围 | `CustodyRecord` | `locationId`、`name`、`address`、`serviceHours`、`acceptsStorage`、`contacts`（TBD-12）、`verificationStatus` | FR-03、FR-05、FR-06、FR-07、FR-08 |
| E-06 | `CustodyRecord` 暂存登记 | 记录一件实物的登记编号与当前保管状态 | `FoundItemPost`(0..1)、`StorageLocation`、`ClaimApplication`(0..*)、`HandoverRecord`(0..1)、`CustodyEvent`、`OwnershipEvidence`(X06 可空)、`ClaimDispute`、`ItemDispositionRecord`、`AuditLog` | `registrationNo {unique}`、`category`、`receivedAt`、`storagePlace`、`registrar`、`status`、`version` | FR-03、06、07、08、10、11、14、15、18、20、21 |
| E-07 | `ClaimApplication` 认领申请 | 记录一次认领请求及其审核进度 | `CustodyRecord`、`UserAccount`、`OwnershipEvidence`、`ClaimReview`、`HandoverRecord`(0..1)、`ClaimDispute`（经 `claim_dispute_claim`） | `applicationNo {unique}`、`applicant`、`submittedAt`、`status`、`version` | FR-10、11、13、14、15、18、19、20 |
| E-08 | `OwnershipEvidence` 归属证据 | 保存归属特征描述与证明材料引用 | `ClaimApplication`、`FileObject`（EVIDENCE）、`CustodyRecord`（X06 可空） | `evidenceId`、`type`、`description`、`fileId`、`submittedAt` | FR-09、10、12、18、19 |
| E-09 | `ClaimReview` 审核记录 | 记录审核决定、理由与时间 | `ClaimApplication`、`UserAccount` | `reviewId`、`reviewer`、`decision`、`reason`、`reviewedAt` | FR-10、FR-19 |
| E-10 | `HandoverRecord` 交付记录 | 记录一次实际交付的时间、经手人与核验方式 | `CustodyRecord`、`ClaimApplication`(0..1)、`UserAccount` | `handoverId`、`handledBy`、`handedOverAt`、`verificationMethod` | FR-11、FR-20、NFR-REL-01 |
| E-11 | `CustodyEvent` 经手记录 | 记录接收/核验/交付等经手历史（只追加） | `CustodyRecord`、`UserAccount` | `eventId`、`type`、`handledBy`、`occurredAt`、`result` | FR-06、07、11、14、21、NFR-SEC-04 |
| E-12 | `ClaimDispute` 认领争议 | 记录争议原因、状态与裁定结论 | `CustodyRecord`、`ClaimApplication`（经 `claim_dispute_claim`）、`UserAccount` | `disputeId`、`openedBy`、`status`、`resolutionCode`、`resolvedBy`、`resolvedAt` | FR-11、14、15、21 |
| E-13 | `ItemDispositionRecord` 逾期处置记录 | 记录处置申请、审批人与处理结果 | `CustodyRecord`、`UserAccount` | `dispositionId`、`ruleVersion`、`initiator`、`approver`、`method`、`status`、`processedAt` | FR-15、FR-21 |
| E-14 | `Notification` 通知 | 记录发给用户的消息、渠道与投递结果 | `UserAccount`、外部消息服务 | `notificationId`、`recipient`、`eventId`、`eventType`、`channel`、`deliveryStatus`、`attemptCount`、`templateCode`、`receiptId`、`readAt`、`sentAt` | FR-06、11、13、14、17、25 |
| E-15 | `ItemTip` 物品线索 | 记录针对寻物信息提交的线索 | `LostItemPost`、`UserAccount` | `tipId`、`submittedBy`、`seenAt`、`seenLocation`、`description`、`status` | FR-17 |
| E-16 | `ContentReport` 举报与处置记录 | 记录举报内容与核查处理结果 | `FoundItemPost` / `LostItemPost`、`UserAccount`、`ModerationRecord` | `reportId`、`reporter`、`type`、`status`、`reason`、`resolution`、`resolvedBy`、`resolvedAt` | FR-22 |
| E-17 | `AuditLog` 审计日志 | 记录关键数据访问与变更（只读，不可改删） | 上述受保护实体 | `logId`、`actor`（人工操作不为空）、`action`、`targetId`、`result`、`occurredAt`、`detail` | FR-01、06、07、10、11、12、14、15、21、22、23、NFR-SEC-04 |

## 2 CRC 自检

- 17 个分析类（E-01～E-17）均有单一职责表述；无「系统管理类」「工具类」式万能类；无孤立类（每个类至少有一条关联或一次协作）。
- 职责最重的三类 `CustodyRecord`、`ClaimApplication`、`Notification` 分别有状态图 S01、S02 与顺序图 D06/D07/D11 重点覆盖。
- `CustodyEvent` 只追加、`AuditLog` 不可改删、`CustodyRecord` 与 `FoundItemPost` 分开持有保管/可见性状态——与 [状态图说明](../state/README.md) 和 [API 设计](../../docs/design/api-design.md) 的守卫一致。
- `Notification` 记录粒度按 X12 候选（事件+接收人+渠道分记录）预留，与 D11 单条记录逐渠道更新的差异保留至裁决。

## 3 相对第 13 周原稿的同步项（供核对）

| 类 | 同步内容 | 依据 |
|---|---|---|
| E-01 | 补 `displayName`（姓名是否必需见 TBC-01） | ER `user_account.display_name`；API #1/#3/#38 返回 `name` |
| E-03/E-04 | 补 `previousStatus` / `previousStatus` | 状态图 S03 恢复回下架前状态；ER `previous_status` |
| E-05 | 补 `acceptsStorage`、`contacts` | API #6/#42；ER §4.8；设计输入「不接收暂存岗位排除在移交候选外」 |
| E-06 | 补 `storagePlace`、`version` | API #14/#16；设计输入「库位仅内部」；ER `version` |
| E-07 | 补 `version` | ER/API 幂等与并发 |
| E-08 | `fileRef` → `fileId`（EVIDENCE） | API #45 `POST /files`、#46 代理；ER `file_object` |
| E-12 | `resolution` → `resolutionCode`；协作经 `claim_dispute_claim` | API #20 枚举 `MAINTAIN/REJECT_ALL/APPROVE_ONE`；ER §4.10 |
| E-13 | 补 `status` | API #28/#29 `PENDING_APPROVAL/DISPOSED/REJECTED` |
| E-14 | 补 `attemptCount`、`templateCode`、`sentAt` | 设计输入 §3「模板、状态、次数、回执及时间」；ER §4.4 |
| E-16 | 补 `status`、`resolvedBy`，协作 `ModerationRecord` | API #33～#37；ER `content_report.status`、`moderation_record` |
| E-17 | 补 `detail`；`actor` 人工操作不为空 | API #39/#40；ER §4 / §3 审计要求；设计输入「人工操作不得因 actor 可空而失去责任人」 |

## 4 与设计阶段新增表的关系

ER 设计中另有 8 张辅助/设计表不属于 17 个分析类（CRC 不重复）：`user_account_role`、`role_permission`、`idempotency_key`、`notification_outbox`、`moderation_record`、`file_object`、`post_image`、`claim_dispute_claim`。它们分别承接多对多、幂等、投递、治理记录、文件元数据、配图与争议涉及申请，详见 [ER 设计](../../docs/design/er-design.md) §2 与 §4。

---

**评审请求：**

1. @74tutututu（类图负责人）：核对 17 个类的职责与协作对象是否与类图/建模约定一致；如与类图判断不同，以类图为准并指出需要改的卡片。
2. @sxy0616（活动分支/状态模型）：核对卡片中与状态守卫、活动分支相关的协作（交付、争议、审核、通知）是否与 S01/S02/S03、D04/D06/D07 一致。
