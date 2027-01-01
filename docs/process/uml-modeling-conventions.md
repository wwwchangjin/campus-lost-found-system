# 校园失物招领与暂存认领系统 UML 建模命名与协作约定

**版本** v0.3 · [#136](https://github.com/wwwchangjin/campus-lost-found-system/issues/136) 待评审　　**日期** 2026-12-31

上一版 v0.2（2026-12-10）由 sxy0616 在 [#56](https://github.com/wwwchangjin/campus-lost-found-system/pull/56) 批准后合并。

本约定供 UML 类图、状态图、顺序图及 SRS 整合使用。类名沿用 SRS v3.0 第 7.1 节的 `E-01` 至 `E-17`。需求的优先级、范围和确认状态以团队评审后的 SRS 为准。[SRS v3.0 草稿](../requirements/srs-v3.0.md) · [用例场景](../requirements/use-cases.md)

## 分析类图

本图展示 17 个业务实体及关键属性。界面、服务和调度触发的职责见[顺序图 §0.2 生命线清单](../../models/sequence/README.md#02-生命线清单)。

[查看 SVG 原图](../../models/class/class-diagram.svg) · [下载 draw.io 源文件](../../models/class/class-diagram.drawio)

![校园失物招领与暂存认领系统 UML 分析类图](../../models/class/class-diagram.svg)

## 1. 分析类名称

| SRS 实体编号 | 中文名称 | 英文类名 | 职责 |
| --- | --- | --- | --- |
| E-01 | 用户账户 | `UserAccount` | 表示系统账户，关联校园身份和角色。 |
| E-02 | 角色与权限 | `Role` | 表示系统角色及其权限集合。 |
| E-03 | 寻物信息 | `LostItemPost` | 表示失主发布的寻物启事，记录寻找或找回情况。 |
| E-04 | 招领信息 | `FoundItemPost` | 表示拾得者发布的招领信息，维护发布状态及公开与非公开描述。 |
| E-05 | 暂存点 | `StorageLocation` | 表示接收、保管和交付实物的服务点，记录地点与服务时段。 |
| E-06 | 暂存登记 | `CustodyRecord` | 表示一件实物在系统中的暂存登记，记录登记编号、当前暂存点和保管状态。 |
| E-07 | 认领申请 | `ClaimApplication` | 表示申请人对某件暂存物品提出的认领请求，记录受理和审核进度。 |
| E-08 | 归属证据 | `OwnershipEvidence` | 表示用于证明物品归属的特征描述、照片或购买记录等材料。 |
| E-09 | 审核记录 | `ClaimReview` | 记录审核人对一次认领审核作出的决定、理由和时间。 |
| E-10 | 交付记录 | `HandoverRecord` | 记录实物交付的时间、经手人和现场核验方式。 |
| E-11 | 经手记录 | `CustodyEvent` | 记录接收、核验、交付等实物经手环节的历史。 |
| E-12 | 认领争议 | `ClaimDispute` | 记录多人认领或疑似冒领引发的争议、复核状态和结论。 |
| E-13 | 逾期处置记录 | `ItemDispositionRecord` | 记录长期无人认领物品的处置申请、审批和处理结果。 |
| E-14 | 通知 | `Notification` | 表示发给某位用户的一条单渠道通知，记录业务事件、发送渠道和该渠道的投递状态。 |
| E-15 | 物品线索 | `ItemTip` | 表示师生针对一条寻物信息提交的时间、地点和描述。 |
| E-16 | 举报与处置记录 | `ContentReport` | 记录对公开信息的举报及核查结果，例如驳回或下架。 |
| E-17 | 审计日志 | `AuditLog` | 记录查看敏感证据、角色变更、下架等关键系统操作。 |

## 2. 三张图共用的命名规则

1. **名称与类型。** 类图使用表中的英文类名。属性以 `lowerCamelCase` 命名，每行标一个属性和类型，`[0..1]` 表示可选，`[1]` 或省略多重性表示单值必填。证据的 `description` 与 `fileRef` 按证据类型填写。顺序图的对象生命线采用 UML 的 `对象名:类名` 格式，例如 `record:CustodyRecord`、`application:ClaimApplication`。
2. **参与者沿用用例名称。** 顺序图中的人使用「失主」「拾得者」「暂存点工作人员」「系统管理人员」等名称。失主、拾得者和认领申请人是同一 `UserAccount` 在不同业务中的身份。工作人员和管理员的授权通过 `Role` 表达。
3. **状态归对应对象。** `FoundItemPost` 管线上招领信息的可见性，`CustodyRecord` 管实物暂存状态，`ClaimApplication` 管申请审核状态。`LostItemPost` 独立记录寻物进度。图中提到「待审核」「已领取」等状态时，应能看出是哪个对象的状态。
4. **区分当前状态和历史。** `CustodyRecord` 回答物品当前在什么状态、由哪个点保管。`CustodyEvent` 记录物品曾由谁经手。`AuditLog` 记录针对系统数据的关键访问或变更。一次业务操作可以同时产生相应的经手记录和审计日志。

## 3. 跨图业务规则

| 约定 | 在图中如何表达 | 需求或用例 |
| --- | --- | --- |
| 发布招领和实物接收各自推进 | 状态图以 `CustodyRecord` 表示实物生命周期。由工作人员实际接收并登记后进入「已入库」。顺序图把发布与接收确认画成不同事件。 | FR-04、FR-06、FR-07 · UC-04、UC-06、UC-07 |
| 接收时间必填，业务编号唯一 | 实际接收时创建暂存登记，`CustodyRecord.receivedAt` 的多重性为 `[1]`。`CustodyRecord.registrationNo` 与 `ClaimApplication.applicationNo` 各自在所属记录中全局唯一。并发登记发生编号冲突时重试。 | FR-06、FR-07、FR-18、AC-07-1、AC-07-2、AC-18-1 · UC-06、UC-07、UC-18 |
| 支持现场登记和现场领取 | 已发布的招领信息可尚无暂存登记，现场登记可无招领信息。现场交付经核验确认，交付记录可无认领申请。 | FR-06、FR-07、FR-11 · UC-06、UC-07、UC-11 |
| 核验通过后确认一次有效交付 | 审核通过由 `ClaimReview` 留痕，实际交付结果由 `HandoverRecord` 留痕。确认交付后 `CustodyRecord` 进入「已领取」。再次确认时保留原交付记录。 | FR-10、FR-11 · UC-10、UC-11 |
| 未结争议期间暂停交付 | `ClaimDispute` 跟踪待复核状态和裁定结果。状态图标注交付的守卫条件，顺序图展示有未结争议时拒绝交付的分支。 | FR-14 · UC-14 |
| 到期物品按已确认规则处置 | 规则已确认后，由授权人员发起处置申请并创建 `ItemDispositionRecord`，另一名授权人员审批。有未结争议或进行中的认领申请时，暂缓处置。 | FR-15 · UC-15 |
| 归属证据只对授权人员开放 | 顺序图里的核验步骤按角色检查访问权限。公开检索和招领详情只使用允许公开的字段。 | FR-02、FR-04、FR-10、FR-23、NFR-SEC-01 · UC-02、UC-12、UC-23 |
| 通知按渠道记录投递结果 | 按事件、接收人、渠道分别建立 `Notification`，同一事件共用 `eventId`。外部渠道未配置或未获授权时只生成适用的站内记录。外部失败时，站内记录、阅读状态和业务结论照常保留。 | FR-13、FR-25、AC-13-2、AC-25-2 · UC-13、UC-25 |

### 核心关联多重性

多重性列以类图端点为准。

| 左端 | 左端多重性 | 右端多重性 | 右端 | 业务含义 |
| --- | --- | --- | --- | --- |
| `FoundItemPost` | `0..1` | `0..1` | `CustodyRecord` | 招领信息可尚未接收，现场接收登记可无招领信息。 |
| `CustodyRecord` | `1` | `0..*` | `ClaimApplication` | 每份申请针对一件已登记物品。一件物品可没有申请，也可关联多份申请。同一用户同时最多有一份针对同一物品的进行中申请。并行受理策略见 TBC-06。 |
| `CustodyRecord` | `1` | `0..1` | `HandoverRecord` | 每条有效交付对应一件已登记物品，一件物品最多有一次有效交付。 |
| `ClaimApplication` | `0..1` | `0..1` | `HandoverRecord` | 一份申请最多对应一次交付，现场核验后的交付可无申请。 |

### 下架恢复与处置审批

- **招领信息（S03 P5）**　下架时将原可见性 `PUBLISHED` 或 `PENDING_VERIFY` 存入 `FoundItemPost.previousStatus: PublicationStatus [0..1]`。恢复时按该值还原，缺少依据时返回 `422 RESTORE_STATE_UNKNOWN`。管理端的下架和恢复响应包含此字段，公开详情不返回。见 [API 设计](../design/api-design.md)。
- **逾期处置（UC-15）**　按 [API 操作 28、29](../design/api-design.md) 和 [ER 表约束](../design/er-design.md)，`ItemDispositionRecord` 的 `approver` 与 `processedAt` 均标为 `[0..1]`。待审批时两者均为空，审批通过或驳回时两者均必填，审批人须与发起人不同。仅审批通过时将物品置为已处置。

### 通知属性

`Notification.deliveryStatus` 使用 [API 枚举 DeliveryStatus](../design/api-design.md)，取值为 `PENDING`（待投递）、`SENT`（成功）、`FAILED`（失败）、`RETRYING`（重试中）。退订属于订阅偏好，发送及重试前须核对授权。站内成功表示通知可查询，已读时间由 `readAt` 单独记录。外部成功表示服务方已受理，`receiptId` 保存服务方返回的回执标识。外部渠道选型见 TBC-04。

顺序图 D11 在同一条记录上更新各渠道结果，类图 E-14 按事件、接收人和渠道分别建记录。两种方案的差异由[模型一致性冲突表 X12](../reviews/model-consistency.md) 跟踪，记录粒度待组内裁决。

## 4. 组内确认与追溯

- **类图负责人**确认类名、含义、关键属性和关联多重性。调整名称时同步更新本表，已有 `E-xx` 编号可继续用来追溯同一实体。
- **状态图负责人**以 `CustodyRecord` 为主绘制状态图，在转换上标出触发事件和守卫条件。若需要展示补证和复审，可为 `ClaimApplication` 单独画状态图。
- **顺序图负责人**用表中的类名标注对象生命线，在图题或图注附对应 `UC-xx`。用登记编号、审核决定和交付结果核对顺序图与状态图是否一致。
- **SRS 整合负责人**在需求追溯矩阵中以 `FR/NFR`、`UC` 和图名定位需求与模型。类名、状态含义或业务规则发生变化时，在对应 Issue 或 PR 中记录原因和受影响的图。

**待确认的范围**　在线认领入口、通知渠道、争议处置及本校保管期限仍按 SRS 的待确认项处理。需要画出这些场景时，在图注注明其状态，供组内评审。[SRS v3.0 §11.1 待确认清单](../requirements/srs-v3.0.md#111-待确认清单tbc)
