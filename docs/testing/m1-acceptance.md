# M1 信息发布与检索 · 验收记录

**2027-01-02 核对结果**　[#140](https://github.com/wwwchangjin/campus-lost-found-system/pull/140) 已合入主线。公开检索与详情已完成主要路径联调；重启验证、独立交叉复测和性能与易用性实测尚未全部登记，不能据此签署 M1 整体验收。

[里程碑](https://github.com/wwwchangjin/campus-lost-found-system/milestone/1) · [迭代计划 §4.3](../process/iteration-plan.md) · [实现与测试索引](../requirements/traceability-matrix-v1.md#m1-coverage) · [测试用例库](test-cases-v0.1.md) · [发布回归清单](../design/m1-posts.md)

## 1. 已取得的证据

### 1.1 主线集成复核（2027-01-02）

[main@006c2df](https://github.com/wwwchangjin/campus-lost-found-system/commit/006c2df9db6944aa0a8ae1949cd65f0961d015ed) 的 [verify](https://github.com/wwwchangjin/campus-lost-found-system/actions/runs/53276695905/job/164989702783) 成功。#140 的 `78a9eff` 获 sxy0616 批准。按 [#108 的验证记录](https://github.com/wwwchangjin/campus-lost-found-system/issues/108)，后端 41 项、Vitest 10 项、HTTPS Playwright 10 项通过。以下按测试实际覆盖范围归档，不将 PR 批准当作联合验收签字。

| 组别 | 主线可复核证据 | 不覆盖的部分 |
| --- | --- | --- |
| T01、T02、T03 | [真实接口联调](../../frontend/e2e/public-integration.spec.ts)发布带图寻物，本人可见版本；退出后按类别与关键词检索，可加载公开图且不显示版本。[发布测试](../../frontend/e2e/posts.spec.ts)核对纯文字拾物为未接收 | 真实入库在 M2 验证；重启及固定 21 条翻页未在本轮复测 |
| T04 | [会话与管理](../../frontend/e2e/start.spec.ts)核对学生访问管理 API 被拒、管理员授权与撤销、退出；[ApplicationTest](../../backend/src/test/java/edu/campus/lostfound/ApplicationTest.java)检查非本人写入拒绝、原记录保持、并发与回滚 | 不覆盖尚未启用的库存及审核操作；待独立账户交叉复核 |
| T05 | [FoundAutoPublishTest](../../backend/src/test/java/edu/campus/lostfound/FoundAutoPublishTest.java)检查独有特征不进入公开响应且无法按该特征检索。发布测试核对带图仅登记的详情和文件均为 404，ApplicationTest 覆盖线索图普通及 Range 请求 | 待独立复核页面、网络响应与字段白名单；材料逐次授权及 AC-12-3 差异继续在 M2 核对 |
| T03、T06 | Windows 隔离副本执行 `npm ci`、`npm test`（10/10）、`npm run build` 通过。[公开页面用例](../../frontend/e2e/public-items.spec.ts)在 Chrome、Edge 各通过 3/3，覆盖 375px 窄屏、未确认接收、空配图、争议及终态隐藏领取指引、长文本布局 | 首次预览缺本地 TLS 证书，改用仅回环 HTTP 静态预览和模拟 API。未在本机重跑 Docker 后端或 HTTPS 联调，不是性能采样或真人测试 |

### 1.2 历史基线（2027-01-01，合入 #140 之前）

核对的是 [main@c82aa34](https://github.com/wwwchangjin/campus-lost-found-system/commit/c82aa34c8516e027d5e482977fe9a9bca06b1fc1) 的 [GitHub Actions 日志](https://github.com/wwwchangjin/campus-lost-found-system/actions/runs/53131689804/job/164529428863)。该版本已合入 [#128](https://github.com/wwwchangjin/campus-lost-found-system/pull/128)，包含 [#141](https://github.com/wwwchangjin/campus-lost-found-system/pull/141)。执行环境见 [M1 工作流](../../.github/workflows/ci.yml)，使用 Ubuntu、JDK 21、PostgreSQL 17 测试容器、Node 22 和 Chromium。以下结果仅属于这次运行。

| 验证项 | 实测结果 | 证据边界 |
| --- | --- | --- |
| 后端、迁移、权限 | Maven verify 共 41 项，失败、错误、跳过均为 0。含 ApplicationTest 19 项、FoundAutoPublishTest 1 项、MigrationTest 1 项 | 全套计数包含材料模块，不能作为 M1 用例通过数 |
| 覆盖率 | JaCoCo 全项目行覆盖 569/641，约 88.8% | 需另按评审确认的核心模块范围统计 |
| 前端 | Vitest 3 项通过，生产构建通过，HTTPS Playwright 6 项通过 | [登录流程](../../frontend/e2e/start.spec.ts)及[发布与维护](../../frontend/e2e/posts.spec.ts)。含匿名 API 断言，尚未覆盖 #140 真实页面 |
| 检索采样 | MockMvc 下 1000 条合成记录、100 次查询，P95 为 5.55 ms | 仅测同一关键词的两种排序和翻页。未包含移动网络、渲染和全部组合筛选，不能据此判定 T06 通过 |

**本次契约静态检查**　以 `c82aa34` 为实现基准，核对操作 48 的分页、字段白名单和操作 9 的请求体。OpenAPI 3.0.3 校验通过，YAML 与 JSON 等价，48 个操作与接口总表和概要设计附录 B 逐项一致。22 组正反例覆盖列表及字段 9 组、页码 5 组、更新请求 8 组。角色、属主、当前状态和事务回滚须由运行时测试判定。

## 2. 复测准备

1. 记录候选 main 的完整 SHA、CI 链接、操作系统、数据库、浏览器、设备尺寸、网络与开关值。使用独立测试环境、两个不同的 R2 合成账户甲和乙、无 R2 的账户及匿名窗口。准备第二名 R2 时沿用授权流程。报告不得保存口令、Cookie、令牌或真实身份资料。
2. 在具备 Docker Compose 的隔离环境按[部署说明](../../deploy/README.md)执行 `bash scripts/dev.sh up`，访问 `https://127.0.0.1:8443`。自动化复跑沿用工作流的 Maven、前端构建与 HTTPS 步骤。重启验证保留数据卷，执行 `docker compose --env-file .local/dev.env restart api`，就绪后以独立会话复查。
3. 甲发布合成寻物“蓝色折伞 M1A”，登记纯文字拾物“黑色耳机 M1B”，地点“体育馆”，独有特征“内侧有蓝色标记”。另登记附合成图的“灰色耳机 M1C”。记录各自 ID。无图公开路径仅在开启演示开关时执行，关闭开关后另建新帖，不用历史可见性推断策略。
4. 孟圣雨组织执行。王长今核对需求覆盖，宋新悦复核数据，徐千顺复核权限和部署。交叉验收记录实际执行人和独立复核人，不预填签字。

## 3. 演示顺序与结果判定

| 验收组 | 步骤与判定 | 本次证据及缺口 |
| --- | --- | --- |
| M1-T01 发布 | 对照 M1A/B/C，先试缺项、合成敏感串及独有特征重合，422 后无新增。修正重提，A 为寻找中，B 在演示开关开启时公开，C 仅登记。重启后按 ID 核查 A、B，C 仍不可公开 | 发布自动化有证据。待补重启前后记录及关闭开关的现场复测 |
| M1-T02 检索 | 访客组合类别、关键词、日期、地点找到 B。核对无结果、下架及分页。在固定数据集用 21 条匹配记录按每页 20 条翻页，ID 并集等于预期且无交集 | 已通过真实页面类别与关键词联调。待补四条件组合及固定数据集跨页核对 |
| M1-T03 详情 | 打开 B，显示未确认接收，不显示库位、领取地点或领取承诺。打开证明指引，核对隐私提醒。用已发布寻物图核对顺序和匿名显示 | 真实接口核对未接收，模拟页面及 #27 指引走查有记录。实际接收、核验与交付留至 M2 |
| M1-T04 本人维护 | 按下表核对列表、并发、权限及结束状态。甲把 A 标记已找回，公开详情显示最新状态，默认检索不再列出，本人仍可查 | 接口及本人页面有测试。待独立账户与公开页交叉验证 |
| M1-T05 隐私 | 访客检索独有标记无匹配，列表、详情、源码及网络响应无私有字段。C 的详情及文件均 404。匿名普通请求和 Range 请求访问线索图均不能获得内容。越权写入后比较数据库快照 | 主线有权限、文件路由和图片测试。待页面与独立复核记录 |
| M1-T06 性能与易用性 | 按 TC-24-01～04 采集 100 次组合检索、抽查 10 条结果，测首页、检索、详情各 10 次。记录 5 名首次使用者的完成情况和375px 窄屏走查，按用例库补齐浏览器矩阵 | 已有服务端初样及双浏览器窄屏回归。P95 ≤ 3 秒等指标为拟议值，待环境确认和实测 |

### 本人维护的补充检查

依据 [API 操作 48、5、9](../design/api-design.md#my-lost-posts) 和 [Issue #106](https://github.com/wwwchangjin/campus-lost-found-system/issues/106)，使用合成夹具避免触发发布频率限制。

| 输入或操作 | 需要观察的结果 |
| --- | --- |
| 甲有 11 条未下架记录、另有 1 条下架记录。乙另有帖子，部分更新时间相同 | 第 1～3 页依次为 10/1/0 条，hasNext 为 true/false/false。同一时间按 ID 升序。乙附加甲的 publisherId 仍只见乙的帖子。检查 no-store 和字段白名单 |
| 分别使用访客、无 R2 账户及合法会话。传入 abc、0、负页码 | 未登录 401，无 R2 权限 403。合法会话下非整数 400，非正数 422。拒绝响应不含目标记录 |
| 本人详情取版本，两窗口并发编辑。乙或已撤销 R2 的甲尝试写入 | 并发只有一次成功，另一次 409。越权 403，拒绝时不覆盖已提交结果 |
| 已找回或已关闭时请求重开，含 confirm=true。下架帖直接修改。合成环境模拟审计失败 | 依次核对 422、409、503。逐项确认正文、时间、版本与历史未被越权或失败写入改变 |

## 4. 联合验收回填与发布

每次复测追加记录，注明本轮候选 SHA、执行环境和时间。下列为待执行清单，现场按用例记录实际差异。失败附缺陷 Issue、复测提交和结果，受阻或不适用说明原因。

| 组别 | 候选 SHA、环境、日期 | 执行人与复核人 | 需回填的实际结果与证据 | 联合验收 |
| --- | --- | --- | --- | --- |
| M1-T01 | 待登记 | 待登记 | 重启前后同 ID 查询、数据库快照 | 待复测 |
| M1-T02 | 待登记 | 待登记 | 筛选响应、跨页 ID、空结果截图 | 待交叉复核 |
| M1-T03 | 待登记 | 待登记 | 未接收详情、证明指引及图片截图 | 待交叉复核 |
| M1-T04 | 待登记 | 待登记 | 版本冲突、越权、审计回滚与公开页 | 待复测 |
| M1-T05 | 待登记 | 待登记 | 脱敏字段对照与文件响应 | 待复测 |
| M1-T06 | 待登记 | 待登记 | 原始计时、浏览器与走查表 | 待实测 |

- [ ] #140 已获非作者批准；发布前完成契约交叉复核，记录最终 main SHA、CI 及演示入口。
- [ ] 按批准范围逐条核对 AC、T01～06、覆盖率与缺陷，解决阻断项。FR-17 未获批准时注明延后原因。TBC-08、TBC-11 保留实际评审结论和适用范围。
- [ ] 将证据回填到对应 Issue，记录验收人、日期、遗留问题和复测结果。确认通过后再登记 Release、演示链接及里程碑关闭情况。

本次只归档现有 CI 和验收准备。未登记人工通过、签字或 Release。
