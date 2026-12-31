# 数据库与接口核对记录

[Issue #83](https://github.com/wwwchangjin/campus-lost-found-system/issues/83) · 以 main@70adab4 的 [API v1.2](api-design.md)、[OpenAPI](api/openapi.yaml) 和 [架构 §3](architecture-design.md) 为基线。字段定义及事务规则见 [ER v1.0](er-design.md)。以下为设计审查，执行结果在对应迭代记录。

## 1 接口与持久化

编号沿用 API §2，按方法和路径匹配 OpenAPI。常规字段从 camelCase 映射到 snake_case，资源 id 对应各表主键，操作人取当前认证身份。表中列出主责读写、字段差异及派生值。授权、审计和幂等按 ER §7 统一执行。分页、CSRF、traceId、会话和表单确认参数不作为资源属性保存。

| 编号 | 接口 | 数据来源和处理 |
|---|---|---|
| 1 | `POST /auth/login` | user_account.campus_identity_key 定位账户，display_name → displayName（字段必返，值可空），user_account_role 联 role.name。凭据只交认证服务 |
| 2 | `POST /auth/logout` | 注销会话，不删 user_account |
| 3 | `GET /auth/me` | 同 #1 读取当前角色，authMode 来自认证配置 |
| 4 | `GET /public/items` | lost_item_post 与 found_item_post 按 category、时间、地点检索。公开描述生成 summary，排除下架、已处置与私有内容 |
| 5 | `GET /public/items/{id}` | 帖子按 post_id 定位，关联可公开的 custody_record 与 storage_location，未接收不推断领取地点。仅寻物帖发布者本人额外取得 lost_item_post.version。详情必返 images，按下方规则聚合 post_image.file_id |
| 6 | `GET /public/storage-locations` | storage_location 仅取 VERIFIED 且 accepts_storage，排除 contacts |
| 7 | `GET /public/evidence-guidance` | 配置生成 types、privacyNotes，无业务表写入 |
| 8 | `POST /lost-posts` | lost_item_post 保存 category、lost_at、lost_location、description、contact_visibility，图片 ID 写 post_image |
| 9 | `PATCH /lost-posts/{id}` | lost_item_post 按 publisher_id 和 #5 或上次更新返回的必填 version 更新 description、search_status，confirm 仅用于校验及审计 |
| 10 | `POST /lost-posts/{id}/tips` | item_tip 保存 lost_item_post_id、submitted_by、seen_at、seen_location、description，images 关联 post_image |
| 11 | `GET /lost-posts/{id}/tips` | 按 lost_item_post_id 查 item_tip 和有权访问的图片 |
| 12 | `POST /found-posts` | found_item_post 保存 category、found_at、found_location、public_description、private_features，图片关联 post_image |
| 13 | `GET /found-posts/{id}/receipt` | 按 found_item_post_id 读 custody_record 和 storage_location，receipt.state 由接收事实及核实状态派生 |
| 14 | `POST /custody-records` | custody_record 的 found_item_post_id 可空，另存 category、received_at、storage_location_id、storage_place、registrar_note、private_features、found_at、found_location，生成 registration_no 并写 custody_event |
| 15 | `GET /custody-records` | custody_record 按本点、编号、类别、状态过滤 |
| 16 | `GET /custody-records/{id}` | custody_record 联 storage_location，分别聚合 custody_event 和 claim_application，防止关联重复计数 |
| 17 | `GET /custody-records/{id}/events` | custody_event 按 custody_record_id 查 handled_by、occurred_at、type、result |
| 18 | `POST /custody-records/{id}/disputes` | claim_dispute 保存 reason、description，claimIds 写 claim_dispute_claim，冻结 custody_record |
| 19 | `GET /disputes` | claim_dispute 按登记和状态查，关联表聚合 claimIds |
| 20 | `POST /disputes/{id}/resolve` | claim_dispute 的 resolution_code、selected_claim_id、resolution 对应 resolution、claimId、conclusion，同步申请与登记 |
| 21 | `POST /custody-records/{id}/handover` | handover_record 存 claim_application_id、verification_method、recipient_checked、second_confirm、note。handled_by → handedOverBy，联写登记和经手 |
| 22 | `POST /custody-records/{id}/claims` | claim_application 存 ownership_description，evidences 拆为 ownership_evidence，文件引用 file_object |
| 23 | `GET /claims/{id}` | claim_application 联 ownership_evidence、claim_review，按提交、补证和决定生成 timeline，状态派生 nextStep |
| 24 | `GET /claims` | claim_application 按本人或本点过滤，申请人脱敏 |
| 25 | `POST /claims/{id}/evidences` | 每个 files 元素追加 ownership_evidence 的 file_id、type 和本批 description，更新申请版本与状态 |
| 26 | `POST /claims/{id}/review` | 请求 version → claim_review.reviewed_version，另存 reviewer_id、decision、reason，更新 claim_application |
| 27 | `GET /claims/{id}/evidences` | ownership_evidence 按 claim_application_id 查询，仅返回授权元数据 |
| 28 | `POST /custody-records/{id}/dispositions` | item_disposition_record 写 method、initiator_id、initiated_at、rule_version |
| 29 | `POST /dispositions/{id}/approve` | decision 映射 item_disposition_record.status，写 reason、approver_id、processed_at，通过后更新登记 |
| 30 | `GET /notifications` | notification 按 recipient_id 查，read_at 为空计未读，模板与事件生成标题、内容、链接 |
| 31 | `POST /notifications/{id}/read` | notification 仅本人首次标记写 read_at |
| 32 | `PUT /me/notification-preferences` | channels → user_account.notification_channels，外部同意独立核实 |
| 33 | `POST /reports` | content_report 保存 target_type、target_id、type，description → reason。合并标记与数量按业务规则计算 |
| 34 | `GET /reports` | content_report 按状态过滤，报告人按权限展示 |
| 35 | `POST /reports/{id}/resolve` | content_report 更新 status、resolution、resolved_by、resolved_at，涉及下架时写 moderation_record |
| 36 | `POST /admin/contents/{type}/{id}/restore` | moderation_record 记录恢复人和时间，恢复帖子 previous_status，理由进 audit_log.detail |
| 37 | `POST /admin/contents/{type}/{id}/takedown` | moderation_record 保存 source、reason、report_id 和 previous_status，巡查允许无举报 |
| 38 | `GET /admin/users` | user_account 联 user_account_role、role。maskedIdentity 按授权脱敏 |
| 39 | `PUT /admin/users/{id}/roles` | roles 映射 role.name，替换 user_account_role，变更前后值及 reason 写 audit_log.detail |
| 40 | `GET /admin/audit-logs` | audit_log 按 actor_id、action、target_id、occurred_at 过滤，detail 脱敏 |
| 41 | `GET /admin/storage-locations` | storage_location 查询全部点位，verified 由 verification_status 派生 |
| 42 | `POST /storage-locations` | storage_location 存 name、address、service_hours、accepts_storage、contacts |
| 43 | `PUT /storage-locations/{id}` | 按授权点位更新 storage_location，同 #42 |
| 44 | `POST /admin/storage-locations/{id}/verify` | storage_location 更新 verification_status，核实人和时间写 audit_log |
| 45 | `POST /files` | file_object 保存 owner_id、purpose、storage_key、mime_type、size_bytes，原件写私有存储，status → fileStatus |
| 46 | `GET /files/{id}/content` | file_object 联 post_image 或 ownership_evidence 校验可见性，ITEM_TIP 沿用 #11，未授权返回 404，证明访问逐次写 audit_log |
| 47 | `DELETE /files/{id}` | 锁 file_object 查两类引用，有引用返回 409 FILE_IN_USE，无引用才写 status、deleted_at |

**#5 详情配图**（FR-03、FR-12，AC-12-2）。以 `post_image.target_id = post_id` 匹配当前帖子，寻物帖限定 `target_type = 'LOST_POST'`，招领帖限定 `'FOUND_POST'`。按 `file_id` 关联 `file_object`，仅保留 `purpose = 'PUBLIC_IMAGE'` 且 `status = 'ACTIVE'` 的行。按 `sort_order ASC, image_id ASC` 聚合为 `images`（文件 UUID 数组），无图返回 `[]`。不混入 `ITEM_TIP` 或证明材料，不返回存储键。列表 #4 不聚合配图，避免一帖多图影响分页和计数。

## 2 联审结论与依赖

| 项目 | 数据库设计处理 | 仍需确认 |
|---|---|---|
| HLD-01 | PostgreSQL 17 与 ADR 一致 | 部署镜像与 CI 版本在工程建立时验证 |
| HLD-02、03 | ER §7.1 同事务保存请求身份、真实目标和响应快照 | API 与架构确认期限、过期响应及快照保留策略 |
| HLD-04 | 登记审计失败 503 AUDIT_FAILED，删除未引用文件 204，已引用 409 | 已同步 OpenAPI，文件冲突码为 FILE_IN_USE |
| [PR #81](https://github.com/wwwchangjin/campus-lost-found-system/pull/81) | 已合并。displayName 对应 display_name，fileStatus 对应 file_object.status，previousStatus 对应 previous_status。审核必传 version | #9 首次编辑从 #5 本人详情取得 version |
| [PR #82](https://github.com/wwwchangjin/campus-lost-found-system/pull/82) | #14 允许无帖登记，#21 以事务内复查为准 | 已合并。D04 限定通知对象，D07 明确行锁、审计回滚与提交后通知，同键重放见 ER §7.1 |
| X06 | 证据归属按申请或登记二选一建模。现场核验通过不生成交付 | 现场决定、证据范围、授权与过期规则需业务和 API 联审，见下文 |
| X08 | 同人同物的部分唯一索引与其他申请阻塞判定分别执行 | PENDING、NEED_MORE 为候选集合，其他已通过申请如何阻塞须裁决，未决时禁止自动放行 |
| X09 | 维持争议继续冻结，裁定选中项须在争议范围内 | 撤回、解除冻结与其他申请终态需统一状态图和接口 |
| X12 | 通知按事件、接收人、渠道去重，事件可不关联申请 | 默认提交后处理，事务发件箱待联审 |

**现场核验候选方案（未计入 25 张表）**。建议新增 onsite_verification，使用 verification_id UUID 主键，登记、核验人外键非空，记录受控的领取人引用、方式、决定、理由和时间。用 verification_id 关联本次证据和交付，复合外键验证同一登记。交付时复核领取人一致、核验有效且未撤销。确认前禁止仅凭 verificationMethod 放行或伪造申请。需同步约定本点 R3 写入与读取接口、撤销留痕、个人信息最小范围和保留期限。

X06 若采纳上述方案，在 M2 核验批次追加迁移，同步表数、ER 图、R3 读写权限及 D06/D07 关联，并验证无线上申请的现场交付。

## 3 Flyway 迁移顺序建议

按 [迭代计划](../process/iteration-plan.md) 分批实施。物理脚本与后续依赖见[全系统数据库详细设计 §5](database-detailed-design.md)。下表的版本号对应开发分支，后续批次在合入时分配版本。

| 版本 | 依赖顺序 | 验证重点 |
|---|---|---|
| V1 · M1 | user_account、role、user_account_role、role_permission、audit_log、idempotency_key | 身份唯一、复合键、人工操作人 |
| V2 · M1 | file_object、lost_item_post、found_item_post、post_image、item_tip | 文件用途、帖子版本和公开检索索引 |
| V2.1 · M1 | 图片目标生成外键、检索与属主索引 | #104 分支，校验历史引用 |
| V3 · M1 | lost_post_history | #115 分支，依赖寻物帖和账户 |
| M2 第一批 | storage_location、custody_record、custody_event | 可空唯一帖子引用、不可复用登记号 |
| M2 第二批 | claim_application、ownership_evidence、claim_review、handover_record | 先建申请复合唯一键，后建交付复合外键。X06 裁决后补现场决定与引用，再开放现场交付 |
| M2 第三批 | claim_dispute、claim_dispute_claim、item_disposition_record | 关联表建好后再添加选中项复合外键，功能关闭也复查已有争议 |
| 扩展 | content_report、moderation_record、notification | 举报可空与事件去重。notification_outbox 仅在方案获批后另加迁移 |

每批在 PostgreSQL 17 空库及上一版合成数据副本执行 migrate、validate，再次 migrate 应无待执行项。升级存量表先加可空列，核对缺失值、重复编号与跨登记引用后再回填和收紧约束，禁止伪造历史核验。已应用脚本保持不变。失败先检查事务回滚及历史，已提交版本用新迁移修正。恢复演练使用同一恢复点的库和对象存储，核验授权读取、撤权拒绝及访问审计。

## 4 并发与失败验收方案

使用独立数据库连接和同一组合成数据，以同步屏障控制提交顺序。记录请求键、HTTP 结果、提交顺序及事务完成后的行数。

| 场景 | 操作与预期 |
|---|---|
| 编号重试 | 注入连续编号冲突直至耗尽，409 且登记、经手与成功回执均不增加。无帖成功只增加一条登记 |
| 同键重放 | 两连接同键登记，提交后断开响应并重启，重放仍返回原 ID 和编号。更换操作者、对象、内容或撤权均不得取得原结果 |
| 不同键交付 | 已满足全部守卫，2～10 个独立请求同时确认，恰好一笔成功，其余 409。最终 CLAIMED，交付、成功经手和成功审计各一条 |
| 冻结与交付 | 预检后让争议先提交，交付返回 409，保留 DISPUTED。交付先提交时新争议或处置不得覆盖 CLAIMED |
| 审核与补证 | 同轮并发审核含 NEED_MORE，只有一条决定。从版本 2 发出 NEED_MORE 后变为 3，补证后为 4。用新键提交版本 2 应返回 409 VERSION_CONFLICT，审核行数不变。提交版本 4 成功，历史保留版本 2 和 4 |
| 现场与跨物品 | 无申请核验通过后仍 IN_STORAGE，交付数为零。使用其他登记的申请或证据必须拒绝 |
| 故障注入 | 分别使交付、经手、审计或响应快照写入失败，状态及版本回滚，无成功结果。提交后通知失败保留业务成功 |
| 文件竞争 | 同时关联和软删，最多一方成功。已引用删除返回 409 FILE_IN_USE，软删成功返回 204，随后读取返回 404 且不能重新关联。材料访问审计失败不返回内容 |
| 本人编辑 | 访客及非本人详情不含 version，本人用详情版本首次编辑。缺版本返回 422。同版本并发改帖或下架，旧版本不得覆盖新状态。公开检索不返回私有特征、库位与线索图片 |
