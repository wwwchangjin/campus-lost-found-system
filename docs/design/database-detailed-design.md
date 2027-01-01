# 全系统数据库详细设计

宋新悦 · 第 16 周 · v0.1 联审稿 · [任务 #117](https://github.com/wwwchangjin/campus-lost-found-system/issues/117) · [整合任务 #105](https://github.com/wwwchangjin/campus-lost-found-system/issues/105)

## 1. 设计范围与证据

本稿以 main@5f8de0e 的 [架构 §3](architecture-design.md)、[API v1.2](api-design.md)、[ER v1.0](er-design.md) 及[现场交付联审建议](handover-contract.md)为依据。接口编号见[47 项映射](database-alignment.md)。数据库采用 PostgreSQL 17，由 Flyway 顺序迁移。模块通过应用接口协作，必要写入加入同一个本地事务。

| 范围 | 设计状态 | 核对方式 |
|---|---|---|
| M1 账户、审计、幂等、帖子、线索与文件共 11 表 | [#104 的 e7319b1](https://github.com/wwwchangjin/campus-lost-found-system/tree/e7319b1a2792b342a29cb0beb2294ce25790c3af/backend/src/main/resources/db/migration) 有实现，尚未合入本稿基线 | 核对 V1、V2 和 V2.1，测试证据见 §6 |
| 暂存至交付 7 表、争议处置 3 表、治理与通知 4 表 | 14 表设计，含默认关闭的投递待办 | 按 §3～5 联审，开发夹具不作为正式建表依据 |
| 增量和候选 | [#115](https://github.com/wwwchangjin/campus-lost-found-system/pull/115) 的 [lost_post_history](https://github.com/wwwchangjin/campus-lost-found-system/blob/9c47ac56c4f96ac340017709a2937617fede70b4/backend/src/main/resources/db/migration/V3__lost_post_history.sql)、X06 的 onsite_verification 均在 25 表基线之外 | 前者已有分支脚本，后者待裁决。采纳时更新 ER、接口和迁移清单 |

## 2. 数据字典

沿用 [ER 图源](../../models/data/er-diagram.mmd) 的表名与 ER §2 编号。字段后缀 ? 表示允许空值，其他列非空。PK 为主键，UQ 为唯一约束，箭头指向被引用表的主键，例外的复合引用见 §3。状态值域见 ER §6，物理层使用字符串和检查约束。时间使用 timestamptz，传输时保留时区。业务编号不兼任主键。

M1 类型和可空性按分支脚本列出，其他表为拟议物理定义。与逻辑模型相比，V1 将 idem_key 落为 UUID，V2 增加文件摘要，V2.1 用生成列约束多态引用。治理表 report_id 的唯一性按 ER §4.7、通知表 attempt_count 的 smallint 类型按 ER §4.4 补齐。public_item 是只读查询视图，不计入表数。

### 2.1 账户与审计

| 编号与表 | 字段及类型 | 主外键与唯一键 |
|---|---|---|
| T-01<br>`user_account` | account_id uuid<br>campus_identity_key text<br>display_name text?<br>status text<br>created_at timestamptz<br>updated_at timestamptz<br>notification_channels jsonb? | PK (account_id)<br>UQ campus_identity_key |
| T-02<br>`role` | role_id uuid<br>name text | PK (role_id)<br>UQ name |
| T-03<br>`user_account_role` | account_id uuid<br>role_id uuid<br>granted_at timestamptz<br>granted_by uuid? | PK (account_id, role_id)<br>account_id → user_account<br>role_id → role<br>granted_by → user_account |
| T-04<br>`role_permission` | role_id uuid<br>permission_code text | PK (role_id, permission_code)<br>role_id → role |
| T-19<br>`audit_log` | log_id uuid<br>actor_id uuid?<br>action text<br>target_type text<br>target_id uuid?<br>result text<br>detail jsonb?<br>occurred_at timestamptz | PK (log_id)<br>actor_id → user_account |
| T-20<br>`idempotency_key` | idem_key uuid<br>endpoint text<br>request_hash varchar(64)<br>response_status integer?<br>response_body jsonb?<br>created_at timestamptz<br>expires_at timestamptz?<br>actor_id uuid<br>target_key text<br>result_id uuid? | PK (idem_key, endpoint)<br>actor_id → user_account |

### 2.2 发布与文件

| 编号与表 | 字段及类型 | 主外键与唯一键 |
|---|---|---|
| T-06<br>`lost_item_post` | post_id uuid<br>publisher_id uuid<br>category text<br>lost_at timestamptz<br>lost_location text<br>description text<br>search_status text<br>previous_status text?<br>created_at timestamptz<br>updated_at timestamptz<br>contact_visibility text?<br>version integer | PK (post_id)<br>publisher_id → user_account |
| T-07<br>`found_item_post` | post_id uuid<br>publisher_id uuid<br>found_at timestamptz<br>found_location text<br>public_description text<br>private_features text?<br>publication_status text<br>previous_status text?<br>created_at timestamptz<br>updated_at timestamptz<br>category text | PK (post_id)<br>publisher_id → user_account |
| T-17<br>`item_tip` | tip_id uuid<br>lost_item_post_id uuid<br>submitted_by uuid<br>seen_at timestamptz<br>seen_location text<br>description text<br>status text<br>created_at timestamptz | PK (tip_id)<br>lost_item_post_id → lost_item_post<br>submitted_by → user_account |
| T-23<br>`file_object` | file_id uuid<br>owner_id uuid<br>purpose text<br>storage_key varchar(255)<br>mime_type varchar(64)<br>size_bytes bigint<br>status text<br>created_at timestamptz<br>deleted_at timestamptz?<br>sha256_hex varchar(64) | PK (file_id)<br>owner_id → user_account<br>UQ storage_key |
| T-24<br>`post_image` | image_id uuid<br>file_id uuid<br>target_type text<br>target_id uuid<br>sort_order integer<br>created_at timestamptz<br>lost_ref uuid?<br>found_ref uuid?<br>tip_ref uuid? | PK (image_id)<br>UQ file_id<br>file_id → file_object<br>生成列依次引用 lost_item_post、found_item_post、item_tip |

### 2.3 暂存与交付

| 编号与表 | 字段及类型 | 主外键与唯一键 |
|---|---|---|
| T-05<br>`storage_location` | location_id uuid<br>name varchar(64)<br>address varchar(255)<br>service_hours text?<br>accepts_storage boolean<br>contacts varchar(255)?<br>verification_status varchar | PK (location_id) |
| T-08<br>`custody_record` | record_id uuid<br>registration_no varchar(32)<br>found_item_post_id uuid?<br>storage_location_id uuid<br>storage_place varchar(64)?<br>category varchar<br>received_at timestamptz<br>registrar_id uuid<br>status varchar<br>version int<br>created_at timestamptz<br>updated_at timestamptz<br>registrar_note text?<br>private_features text?<br>found_at timestamptz?<br>found_location varchar? | PK (record_id)<br>UQ registration_no<br>UQ found_item_post_id<br>found_item_post_id → found_item_post<br>storage_location_id → storage_location<br>registrar_id → user_account |
| T-09<br>`custody_event` | event_id uuid<br>custody_record_id uuid<br>type varchar<br>handled_by uuid<br>occurred_at timestamptz<br>result text | PK (event_id)<br>custody_record_id → custody_record<br>handled_by → user_account |
| T-10<br>`claim_application` | application_id uuid<br>application_no varchar(32)<br>custody_record_id uuid<br>applicant_id uuid<br>submitted_at timestamptz<br>status varchar<br>version int<br>created_at timestamptz<br>updated_at timestamptz<br>ownership_description text | PK (application_id)<br>UQ application_no<br>custody_record_id → custody_record<br>applicant_id → user_account<br>UQ (application_id, custody_record_id) |
| T-11<br>`ownership_evidence` | evidence_id uuid<br>claim_application_id uuid?<br>custody_record_id uuid?<br>file_id uuid?<br>type varchar<br>description text?<br>submitted_at timestamptz | PK (evidence_id)<br>claim_application_id → claim_application<br>custody_record_id → custody_record<br>UQ file_id<br>file_id → file_object |
| T-12<br>`claim_review` | review_id uuid<br>claim_application_id uuid<br>reviewer_id uuid<br>decision varchar<br>reason text<br>reviewed_at timestamptz<br>reviewed_version int | PK (review_id)<br>claim_application_id → claim_application<br>reviewer_id → user_account<br>UQ (claim_application_id, reviewed_version) |
| T-13<br>`handover_record` | handover_id uuid<br>custody_record_id uuid<br>claim_application_id uuid?<br>handled_by uuid<br>handed_over_at timestamptz<br>verification_method varchar(32)<br>recipient_checked boolean?<br>second_confirm boolean<br>note text? | PK (handover_id)<br>UQ custody_record_id<br>custody_record_id → custody_record<br>UQ claim_application_id<br>claim_application_id → claim_application<br>handled_by → user_account<br>复合外键见 §3 |

### 2.4 争议与处置

| 编号与表 | 字段及类型 | 主外键与唯一键 |
|---|---|---|
| T-14<br>`claim_dispute` | dispute_id uuid<br>custody_record_id uuid<br>opened_by uuid<br>status varchar<br>resolution_code varchar?<br>resolved_by uuid?<br>resolution text?<br>opened_at timestamptz<br>resolved_at timestamptz?<br>reason text<br>description text?<br>selected_claim_id uuid? | PK (dispute_id)<br>custody_record_id → custody_record<br>opened_by → user_account<br>resolved_by → user_account<br>selected_claim_id → claim_dispute_claim（复合）<br>选中项见 §3 |
| T-25<br>`claim_dispute_claim` | dispute_id uuid<br>claim_application_id uuid<br>linked_at timestamptz | PK (dispute_id, claim_application_id)<br>dispute_id → claim_dispute<br>claim_application_id → claim_application |
| T-15<br>`item_disposition_record` | disposition_id uuid<br>custody_record_id uuid<br>rule_version varchar<br>initiator_id uuid<br>approver_id uuid?<br>method varchar<br>status varchar<br>processed_at timestamptz?<br>reason text?<br>initiated_at timestamptz | PK (disposition_id)<br>custody_record_id → custody_record<br>initiator_id → user_account<br>approver_id → user_account |

### 2.5 治理与通知

| 编号与表 | 字段及类型 | 主外键与唯一键 |
|---|---|---|
| T-18<br>`content_report` | report_id uuid<br>reporter_id uuid<br>target_type varchar<br>target_id uuid<br>type varchar<br>reason text?<br>status varchar<br>resolution varchar?<br>resolved_by uuid?<br>resolved_at timestamptz?<br>created_at timestamptz | PK (report_id)<br>reporter_id → user_account<br>resolved_by → user_account |
| T-22<br>`moderation_record` | moderation_id uuid<br>target_type varchar<br>target_id uuid<br>report_id uuid?<br>source varchar<br>reason text<br>operated_by uuid<br>previous_status varchar?<br>taken_down_at timestamptz<br>restored_at timestamptz?<br>restored_by uuid? | PK (moderation_id)<br>UQ report_id<br>report_id → content_report<br>operated_by → user_account<br>restored_by → user_account |
| T-16<br>`notification` | notification_id uuid<br>recipient_id uuid<br>event_id uuid<br>event_type varchar<br>channel varchar<br>delivery_status varchar<br>template_code varchar(32)<br>attempt_count smallint<br>receipt_id varchar(64)?<br>read_at timestamptz?<br>created_at timestamptz<br>sent_at timestamptz? | PK (notification_id)<br>recipient_id → user_account<br>UQ (event_id, recipient_id, channel) |
| T-21<br>`notification_outbox` | outbox_id uuid<br>notification_id uuid<br>attempts int<br>next_attempt_at timestamptz<br>last_error text? | PK (outbox_id)<br>UQ notification_id<br>notification_id → notification |

## 3. 数据完整性与事务

### 3.1 身份、发帖与文件

- #1、#3、#39。校园标识非空白且唯一，display_name 可空。R1 表示访客，不写授权表。角色变更串行复核剩余管理员，替换授权和追加审计同成同败。人工操作须有 actor_id，系统动作以 SYSTEM_ 开头。授权范围来自服务端，点位授权来源待定。
- #8、#9、#12。修改时比较当前会话、发布者和读取时版本，版本不符返回 409 VERSION_CONFLICT。下架保存 previous_status，恢复须复核公开条件。#115 拟用 (post_id, version) 保留修改前描述、状态、操作者和时间，与条件更新同事务。
- #10、#11、#45～47。文件大小为 1～10485760 字节，sha256_hex 为 64 个小写十六进制字符。写帖子或线索后按文件 ID 排序锁定，核对属主、ACTIVE 和 PUBLIC_IMAGE，再按提交顺序写关联。三列生成引用由 target_type 决定，只有一列非空。重复挂图使整次发布回滚。
- 软删先锁文件，再复查图片和证据引用。已引用返回 409 FILE_IN_USE，未引用同时写 DELETED 与 deleted_at，成功返回 204。线索图按 #11 授权，父帖公开不扩大权限。证据每次读取均先授权、提交访问审计，再由应用代理读取，审计失败不得返回内容。

### 3.2 实物、核验与交付

同一实物的申请、补证、审核、争议、交付和处置均先用 `SELECT ... FOR UPDATE` 锁定登记行，再查当前状态和关联记录。新增申请也须遵守这一顺序，否则仅锁现有申请无法防止并发插入。登记及申请版本初值为 0，条件更新成功后递增，影响行数为 0 时回滚并重新读取。

| 操作 | 落库条件 | 冲突或失败 |
|---|---|---|
| #14 登记 | 一条招领帖最多对应一条登记。无帖时允许多个 NULL。编号唯一、不可改、不可复用。写 IN_STORAGE、接收经手、审计和幂等结果 | 只对编号冲突换号重试。关联帖冲突不得换号绕过。审计失败整体回滚 |
| #22、#25、#26 申请与补证 | 证据以 `CHECK (num_nonnulls(claim_application_id, custody_record_id) = 1)` 限定归属，文字证据可无文件。审核条件包含登记、申请、PENDING 和版本。成功按旧版本追加决定及审计，补证再递增版本 | 禁止自审。过期版本不产生决定。同轮唯一键防重复，审核通过不改变实物状态 |
| #21 交付 | 锁定登记并重查本点 R3、已入库、核验、争议及其他申请。库侧要求 CHECK (second_confirm IS TRUE)，recipient_checked 显式为 false 时拒绝，缺省不推断为真。指定申请时 (claim_application_id, custody_record_id) 引用申请表 (application_id, custody_record_id) | 条件更新只允许一行。交付、CLAIMED、经手、审计及幂等结果统一提交。唯一约束冲突或必要写入失败回滚 |
| #18、#20 争议 | 锁登记后校验所有申请属于本登记。先写争议及范围，后由 (dispute_id, selected_claim_id) 引用范围表复合主键。仅 APPROVE_ONE 必选一项 | MAINTAIN 维持 OPEN 和 DISPUTED，resolved_at 为空。只有 RESOLVED 写结案时间，撤回不自动解冻 |
| #28、#29 处置 | 记录发起人、时间和规则版本，另一名管理员审批。仅待审批可更新，复查期限和阻塞项 | 驳回保留实物状态。批准才写 DISPOSED、经手和审计。无规则不得执行 |

**X06 与 X08 仍未裁决。** #21 当前未接收现场核验 ID。候选方案将核验决定、登记和受控领取人引用绑定，在锁内比对当事人、有效期、撤销、替代和使用情况。仅按登记号取最近一次通过记录无法证明本次领取资格。缺少可信绑定时拒绝现场交付。阻塞集合建议包含待审、待补证及其他获批申请；只有明确匹配的本次获批申请可以排除。关闭功能入口也要检查存量争议和申请。

### 3.3 幂等、治理和通知

- #14、#20、#21、#26、#29、#35。先核对当前权限，按幂等键和路由占位，随后按登记、申请 ID、文件 ID 的固定顺序获取所需锁。同键匹配还需比较操作者、真实目标和规范化请求摘要。命中时在可变状态判断前回放。结果 ID、状态码和响应体必须一起写入，禁止单独提交空占位。过期处理及快照保留期仍需联审。
- #33～37。举报和治理目标限制为寻物帖或招领帖，服务端校验对象。同一举报最多对应一条治理记录。巡查不建举报单，允许多行 report_id 为空。恢复人和恢复时间成对写入，缺原状态返回 422 RESTORE_STATE_UNKNOWN。举报结果、帖子可见性、治理历史和审计同事务写入。
- #30～32。事件标识可来自交付或裁定，不强制引用申请。按事件、接收人和渠道去重。业务提交后再处理通知，发送失败不回滚交付。仅站内记录写 read_at，外部重试前复查同意和业务条件。

## 4. 查询路径与索引

下列列顺序对应查询前缀。已有主键和唯一约束自动创建的索引不重复建设。M2 和扩展索引均为建议，实施前按真实数据分布检查执行计划。

| 访问路径 | 索引或过滤条件 | 阶段 |
|---|---|---|
| #4、#5 默认更新排序及事件时间排序 | 两张帖子表分别按 (updated_at DESC, post_id) 和 (lost_at 或 found_at DESC, post_id) 建部分索引，只包含 SEARCHING 或 PUBLISHED | M1 分支 |
| 分类与时间 | 两表分别按 (状态, category, 事件时间 DESC, post_id)。地点及描述按公开列字面匹配，普通 B-tree 不加速任意子串 | M1 分支 |
| 图片、线索、文件 | post_image(target_type, target_id, sort_order)，三个生成列各建非空部分索引。item_tip(lost_item_post_id, created_at DESC)，file_object(owner_id, status, created_at DESC) | M1 分支 |
| #39、#40 授权与审计 | user_account_role(role_id)，audit_log(occurred_at DESC, log_id) 及 (target_type, target_id, occurred_at DESC) | M1 分支 |
| #15～17 库存和经手 | custody_record(storage_location_id, status, received_at DESC, record_id)，custody_event(custody_record_id, occurred_at, event_id) | M2 |
| #21、#24、#27 | claim_application(custody_record_id, status)，同人同物进行中部分唯一索引见 ER §4.2。ownership_evidence 按申请或登记各建一个非空外键索引 | M2 |
| 争议和处置复查 | claim_dispute(custody_record_id) 限 OPEN，item_disposition_record(custody_record_id, status) | M2 |
| #30、#34 | notification(recipient_id, created_at DESC, notification_id)，content_report(status, created_at, report_id) | 扩展 |

列表与总数在同一个可重复读快照下查询。列表中排除已找回和已关闭的寻物帖，本人维护可按 ID 读取可见帖子。M1 未接通接收事实时仅返回 NOT_RECEIVED。M2 通过暂存模块接口过滤已处置物品，在分页与计数前应用同一可见性条件。#104 详情返回 images 是联调增量，需 API 负责人复核响应定义。深分页仍需分别检查计数、排序和 OFFSET 开销。

## 5. 迁移与恢复

| 顺序 | 对象及依赖 | 升级核对 |
|---|---|---|
| V1 → V2 → V2.1 | 先账户与审计，再文件、帖子、线索、关联和视图，最后加生成外键和索引 | 检查孤立图片、重复文件、用途与属主。生成列验证目标存在，历史属主与用途需另查 |
| V3（#115 分支） | lost_post_history 依赖用户和寻物帖 | 核对历史版本唯一性、本人索引和旧数据保留。先有 V3 而缺 V2.1 的隔离演示库另建空库重测 |
| M2 第一批 | 点位 → 登记 → 经手 | 检查登记编号、重复关联帖子和非空点位 |
| M2 第二批 | 申请 → 证据与审核 → 交付。X06 获批后先补核验结构及复合引用，再启用现场交付 | 核对跨登记申请、重复交付与审核轮次。既有材料没有核验结论时不得补造通过记录 |
| M2 第三批 | 争议 → 范围表 → 选中项反向外键，随后处置表 | 在交付功能开放前就绪，验证悬空选择、冻结及自批拒绝 |
| 扩展 | 举报 → 治理记录，通知独立建表。投递待办仅在获批后追加 | 保留旧状态及事件去重键，核对失败隔离 |

正式库不加载 R__accounts.sql、R__evidence.sql 或测试凭据。后续脚本号在合入时按已有版本分配。空库和上一版本副本均执行 migrate、validate、再次 migrate，最后一次应无待执行项。发现非空旧夹具但无历史时停止，不自动 baseline。已应用脚本保持校验和，失败先确认事务回滚，已提交变更用新版本修正。生产升级先备份，遇到缺失的低版本脚本须评估前向补迁，禁止重建生产库。

恢复演练使用同一恢复点的数据库与私有对象存储。核对引用、对象大小和摘要，再用合成身份验证获准读取会追加审计，撤权及审计失败均不返回原件。记录恢复点、迁移历史、差异和处置结果。

## 6. 联审验收矩阵

前三项引用 #104 的分支测试记录。本设计稿未执行数据库变更或重新测量性能。

| 场景 | 可复核证据或预期 | 状态 |
|---|---|---|
| 空库、存量 V2、旧夹具 | [MigrationTest](https://github.com/wwwchangjin/campus-lost-found-system/blob/e7319b1a2792b342a29cb0beb2294ce25790c3af/backend/src/test/java/edu/campus/lostfound/MigrationTest.java) 核对升级保留引用、重复迁移和拒绝旧夹具 | #104 分支已测 |
| 本人版本、图序、隐私 | [ApplicationTest](https://github.com/wwwchangjin/campus-lost-found-system/blob/e7319b1a2792b342a29cb0beb2294ce25790c3af/backend/src/test/java/edu/campus/lostfound/ApplicationTest.java) 覆盖本人版本、线索图隔离和公开检索。1000 条匹配记录、100 次串行 MockMvc 请求，单次本地测量 P95 为 5.21 ms | 只计后端，不代表浏览器或大库性能 |
| 材料引用与删除 | [EvidenceTest](https://github.com/wwwchangjin/campus-lost-found-system/blob/e7319b1a2792b342a29cb0beb2294ce25790c3af/backend/src/test/java/edu/campus/lostfound/identity/EvidenceTest.java) 检查并发关联与删除只有一方成功 | 隔离夹具已测，正式核验外键待接入 |
| 两个独立交付与同键重放 | 2～10 个不同键请求仅一笔成功，最终一条交付、一条交付经手和一条对应成功审计。同键断线重试回放原结果，不重复写 | 待 M2 验证 |
| 冻结、跨登记、回滚 | 争议先提交则交付失败。跨登记申请拒绝。分别注入经手、审计、快照失败，库存状态与版本均不变 | 待 M2 验证 |
| 处置与通知 | 自批拒绝。交付或裁定成功后注入投递失败，原结果不变 | 待扩展验证 |
