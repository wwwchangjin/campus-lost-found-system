# M1-03 数据库详细设计与联调记录

对应 [#103](https://github.com/wwwchangjin/campus-lost-found-system/issues/103) 和 [#104](https://github.com/wwwchangjin/campus-lost-found-system/pull/104)。业务依据为 [ER 设计](er-design.md)、[API 契约](api-design.md) #4、#5、#9、#11、#45～47 和 [架构设计](architecture-design.md) §3。本文说明 PostgreSQL 17 上已实现的 M1 物理结构与事务边界，完整列定义见迁移。M2 的交付、争议等表仍按专项联审推进。

## 1. 从空库到可查询

[迁移目录](../../backend/src/main/resources/db/migration) 由 Spring Boot 启动时交给 Flyway 管理。Java 使用 UUID、OffsetDateTime，库内使用 uuid、timestamptz。实体主键默认 gen_random_uuid()。创建时间默认 now()，修改时间由对应写服务同步维护。

| 迁移 | 表与键 | 写入及完整性 |
|---|---|---|
| [V1](../../backend/src/main/resources/db/migration/V1__accounts_and_audit.sql) | user_account、role | campus_identity_key 非空、非空白且唯一。display_name 可空。角色名唯一，仅初始化 R2、R3、R4，访客无账户记录 |
| V1 | user_account_role、role_permission | 分别以账户和角色、角色和权限码组成主键。授权人外键可空。撤销最后一位管理员由授权服务在事务内复查 |
| V1 | audit_log、idempotency_key | 非 SYSTEM_ 操作要求 actor_id。幂等主键由请求键和端点组成，结果 ID、成功状态、响应体必须同时为空或同时有值。占位不得独立提交，由调用方保证 |
| [V2](../../backend/src/main/resources/db/migration/V2__posts_and_files.sql) | lost_item_post、found_item_post | publisher_id 引用账户。寻物进度与招领可见性分别检查枚举，previous_status 保存恢复依据。寻物 version 初始 0，#9 以本人和版本为写入条件。招领公开描述与私有特征分列 |
| V2 | item_tip | lost_item_post_id 和 submitted_by 分别引用寻物帖及提供线索的账户。线索状态初始 NEW，图片权限继承 #11 |
| V2 | file_object、post_image | storage_key 唯一，内容摘要为 64 位小写十六进制，大小 1～10485760 字节。软删状态和时间同时变化。file_id 唯一且引用文件表。只保存对象元数据 |
| [V2.1](../../backend/src/main/resources/db/migration/V2_1__image_references_and_search_indexes.sql) | post_image 及查询索引 | 依据 target_type 和 target_id 生成 lost_ref、found_ref、tip_ref。每行只有一个非空外键，阻止删除仍被引用的帖子或线索。调用方仍只写原有目标字段 |

V2.1 保留 V1、V2 校验和，并为 #115 的 V3 留出顺序。已有 V2 数据升级时由 PostgreSQL 校验历史引用，发现悬空目标应先核对原始记录，不自动丢弃图片。执行过其他分支 V3 的开发库请另建空库按顺序复测，不跳过 V2.1。不要在旧夹具库启用自动 baseline。

本地环境使用独立 m1_dev。R__accounts.sql 只初始化合成账号及登录计数，R__evidence.sql 只提供核验关联夹具。正式环境不执行这两份文件。正式 ownership_evidence 仍依赖现场核验与登记模型，不能把本地表当作正式迁移。启动与旧卷切换见[开发说明](../../deploy/README.md)。

## 2. 写入和图片关联

1. 发布服务从认证主体取得发布人，先写帖子或线索，再在同一事务关联图片。多文件按 file_id 排序锁定，展示顺序单独写入 sort_order。
2. V2 触发器按目标类型查发布者或线索提交者，再锁文件行。仅同一属主的 ACTIVE、PUBLIC_IMAGE 文件通过。文件重复关联由唯一键拒绝，发布服务应回滚本次帖子及全部关联。
3. 删除接口先锁文件，另起一条查询复查图片和证据引用。已有引用返回 409 FILE_IN_USE。成功软删同时设置 deleted_at。已挂图文件不允许改属主、用途或状态。
4. #5 按 sort_order、image_id 读取当前帖子的有效公开图片 ID。过滤同时比较目标类型和 ID，不包含 ITEM_TIP、EVIDENCE、存储键或原始文件名。图片内容仍由 #46 独立鉴权。详情响应的 images 数组与发布分支联调，需 API 负责人同步进 PublicItemDetail。

## 3. 检索路径与索引

| 请求 | 查询路径 | 索引及限制 |
|---|---|---|
| #4 列表 | public_item 只投影公开列，列表限制为 SEARCHING 和 PUBLISHED。时间按遗失或发现时间，含两端。分类精确匹配，地点与关键词为不区分大小写的字面子串 | ix_lost_search、ix_found_search 支持状态、分类、时间的组合。strpos 不使用普通 B-tree 加速任意子串 |
| 更新时间与事件时间 | 默认 updatedAt,desc，另支持 time,desc。ID 和类型用于同时间排序。先计数再分页，REPEATABLE READ 保证同一请求内看到同一快照 | ix_lost_active_recent、ix_found_recent、ix_lost_active_time、ix_found_visible_time。精确计数和大 OFFSET 仍有扫描成本，不能据小样本断言大库无全表扫描 |
| #5 详情 | 用主键定位可见帖子，寻物帖本人额外得到 version。响应禁止共享缓存。下架或未公开返回 404，已找回帖可按 ID 查看 | 主键、ix_image_target、文件主键。三项生成引用的部分索引支持反向外键检查 |
| 其他 | 线索历史、属主文件、审计追溯和角色成员 | ix_tip_post、ix_file_owner_status、ix_audit_time、ix_audit_target、ix_grants_role |

发布状态不代表实物接收。M1 暂无真实登记时返回 NOT_RECEIVED，不推断库位或领取时间。M2 由暂存模块提供公开保管事实，列表和详情同时排除已处置物品。

## 4. 验收记录

执行 `mvn -B -ntp -f backend/pom.xml clean verify`，使用 Testcontainers 新建 PostgreSQL 17 和 SeaweedFS 4.17。2026-12-30 本地 17 项通过，无失败或跳过。

- MigrationTest 从空库执行到 V2，写入样本后升级，复查图片外键、重复迁移零变更、旧夹具库拒绝接管。
- ApplicationTest 覆盖 AC-02-1～3、AC-03-2、本人版本隔离、非公开字段排除、逆序写图和线索图片隔离。1000 条匹配记录，按两种排序各取 50 页，每页 20 条，100 次串行 MockMvc 调用第 95 个有序耗时为 5.21 ms。此数值不含浏览器、网络、并发和渲染。
- EvidenceTest 和 ScopeTest 验证材料归属、并发关联与删除、授权范围。仅在独立联调副本中另行组合 #113～115 并统一文件路由，22 项通过。该副本的结果不代表各分支直接合并即可启动。

合并提醒：#113 的 PostImages 与 #98 的 EvidenceController 都声明了文件内容 GET 和删除 DELETE。合并时每个方法和路径只保留一个入口，按数据库 purpose 分派，保留材料授权与审计。集成测试清理数据时应同时处理引用 file_object 的 ownership_evidence。
