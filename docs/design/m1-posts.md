# M1-02 寻物与拾物发布、本人维护联调清单

王长今负责 [#106](https://github.com/wwwchangjin/campus-lost-found-system/issues/106)。本清单依据 [SRS v3.0](../requirements/srs-v3.0.md)、[追溯矩阵](../requirements/traceability-matrix-v1.md)、[API v1.3 候选稿](api-design.md)、[ER 设计](er-design.md) 和[迭代计划 §4](../process/iteration-plan.md) 编制。联合验收结果见[M1 验收记录](../testing/m1-acceptance.md)。验收时须标明分支和提交号。

## 1. 联调准备

- 与 [M1-01](m1-identity.md) 核对会话。准备两名合成 R2 用户甲、乙和一个访客窗口。分别登录并取得各自的 CSRF 令牌。写请求从会话认定发布者，不接受客户端指定属主。R3 发布权限待 TBC-02 确认。
- 与 [M1-03 的迁移和查询任务](https://github.com/wwwchangjin/campus-lost-found-system/issues/103) 核对空库迁移、图片外键、本人版本和公开响应。登录已随 [#125](https://github.com/wwwchangjin/campus-lost-found-system/pull/125) 入主线，迁移、查询与发布已随 [#128](https://github.com/wwwchangjin/campus-lost-found-system/pull/128) 集成。联合验收时还须核对公开检索页面所用的实际提交。
- 使用真实测试数据库，记录执行前的帖子数、配图关联数和目标记录的更新时间。选用带唯一检索词的合成物品，如“蓝色折伞 M1A”。敏感串测试只用合成占位数据，截图和日志不保留凭据。

## 2. 分功能提交与验收

下表的接口路径统一以 `/api/v1` 为前缀。三个功能分别提交实现、页面及自动化测试，复用已有故事。

| 功能 | 需求与故事 | 接口及输入 | 对应验收 |
| --- | --- | --- | --- |
| 寻物发布 | [#19](https://github.com/wwwchangjin/campus-lost-found-system/issues/19) · US-01 / FR-01 / UC-01 | `POST /lost-posts`，必填 `category, lostAt, lostLocation, description`，选填 `images, contactVisibility` | M1-T01、T05 |
| 拾物发布 | [#22](https://github.com/wwwchangjin/campus-lost-found-system/issues/22) · US-04 / FR-04 / UC-04 | `POST /found-posts`，必填 `category, foundAt, foundLocation, publicDescription`，选填 `privateFeatures, images` | M1-T01，联调 T02、T03、T05 |
| 本人维护 | [#34](https://github.com/wwwchangjin/campus-lost-found-system/issues/34) · US-16 / FR-16 / UC-16 | [操作 48](api-design.md#my-lost-posts) 选帖，操作 5 读取本人版本，再 `PATCH /lost-posts/{id}`，传 `version` 及需更新的 `description` 或 `status` | M1-T04、T05 |

| 追溯依据 | 操作 | 验收观察点 |
| --- | --- | --- |
| AC-01-1 | 甲完整提交寻物帖，访客刷新列表一次，再重启服务查询 | 返回 201、`SEARCHING` 和帖子 ID。一次刷新内可检索，重启后仍能按 ID 找到同一条记录 |
| AC-01-2 | 删除遗失地点后提交，另用接口直接发送相同请求 | 页面提示“遗失地点必填”，接口返回 422 `VALIDATION_FAILED`，无新增帖子或图片关联 |
| AC-01-3、AC-04-2 | 两种公开描述分别放入模拟 18 位证件号，先提交，再遮蔽后重试 | 首次返回 422 `SENSITIVE_CONTENT`，不得发布。修正后按相应策略处理，公开预览、列表和详情均无原串 |
| AC-04-1 | 甲将可识别的测试标记只放入独有特征，访客按类别查找并打开详情 | 在 local 演示配置下无图且校验通过时，验证 201、`PUBLISHED` 与公开可查。保留图片或关闭自动公开时，验证 201、`PENDING_VERIFY`、预览为 null、列表无记录、匿名详情与关联图片读取均为 404。所有公开视图都不得包含该标记。发帖不产生暂存登记，未接收时展示 `NOT_RECEIVED` |
| AC-16-1 | 甲读取本人寻物详情后，提交 `FOUND` | 返回 200 和新版本，公开详情显示已找回，默认检索不再包含该帖 |
| AC-16-2 | 乙带自己的会话和有效令牌直接修改甲的帖子 | 返回 403 `NOT_OWNER`，内容、更新时间与版本不变 |
| AC-16-3 | 甲先提交含敏感串的新描述，再提交合规描述 | 失败时旧内容保留。成功后可核对更新时间、操作人、新内容及新版本 |
| API 操作 5、9 | 甲在两页读取同一版本，第一页保存后第二页提交旧版本，再试省略版本 | 旧版本返回 409 `VERSION_CONFLICT`，缺版本返回 422 `VALIDATION_FAILED`。均保留第一页的结果，重读后再编辑 |

**待评审边界**

API 操作 12 区分已公开和仅登记两种成功结果。自动公开仅在 local 演示配置中默认开启，正式策略及是否需要预审仍待 TBC-11 确认。地点或描述与独有特征疑似重合时返回 422，修正后重提。

M1 拒绝结束后重开及结束状态互转。分别用 `FOUND`、`CLOSED` 帖子附带 `confirm=true` 尝试重开，均应返回 422 `INVALID_TRANSITION`，版本及更新时间不变。下架后直接修改仍应返回 409 `ALREADY_TAKEN_DOWN`。SRS 与 v1.2 历史示例中的可重开起点不同，留待 TBC-08 评审。

## 3. 跨功能回归与交接

1. **公开读取**。用访客、甲、乙分别访问 `GET /public/items` 和 `GET /public/items/{id}`。仅甲读取本人寻物详情时可见编辑用的 `version`，详情响应含 `Cache-Control: private, no-store`。公开响应不得返回联系方式、独有特征、库位及证明材料引用。
2. **配图**。按 API 操作 45～47 上传、读取和删除。绑定时核对 `file_object` 属于当前用户、用途为 `PUBLIC_IMAGE`、状态为 `ACTIVE` 且未占用。分别传入他人文件、证明材料、已删除文件和重复引用，确认拒绝且原关联保持不变。在同一已公开的寻物帖下，分别准备帖子直接关联的公开图和线索关联图。匿名 GET 前者应返回 200 和图片内容。对后者分别发送普通 GET 和带 `Range: bytes=0-1` 的 GET，按 API 操作 11、46 均应返回 404，不得返回图片字节、目标字段或 Content-Range。再由寻物帖发布者本人读取线索图，确认文件确实存在且仅在授权后可读。
3. **事务**。在测试库模拟第二张图关联失败，核对 `lost_item_post` 或 `found_item_post` 与本次 `post_image` 关联一并回滚。并发引用同一文件只能有一个有效关联。已上传的独立文件与本次发帖分开核对。
4. **交接**。每个实现 PR 附测试命令与结果、数据库前后对照、页面复现步骤、CI 链接及未决项。验收人用独立会话复测，将普通读取与 Range 读取的响应状态、字段检查结果、提交号、执行人和日期记录在 [#106](https://github.com/wwwchangjin/campus-lost-found-system/issues/106)。依赖未就绪的场景标为阻塞。
