# AI 使用台账

需求文档维护 王长今 · 台账维护 徐千顺 · [团队分工](../../README.md) · 更新于 2026-12-31

## 第 14～16 周增补 · 2026-12-31 核对

维护人徐千顺 · 任务 [#121](https://github.com/wwwchangjin/campus-lost-found-system/issues/121)。日期采用 PR 提交或本轮核对日期，无法从仓库还原的实际对话日期留待本人确认。表内引用只说明有对应记录。未声明使用情况的任务不计入已确认使用次数。

### 已有依据的使用记录

| 日期及成员 | 任务与证据 | 工具、输入摘要和辅助范围 | 复核方法与未决事项 |
|---|---|---|---|
| 12-17～22 徐千顺 | #66、#71 · PR [#67](https://github.com/wwwchangjin/campus-lost-found-system/pull/67)、[#73](https://github.com/wwwchangjin/campus-lost-found-system/pull/73) · [架构设计 §末](../design/architecture-design.md) | 文档声明 AI 辅助梳理和绘图。具体工具和输入由作者补证 | 对照模块责任、同源入口及交付事务。PR 批准见下表，ADR 决议另记 |
| 12-24 徐千顺 | #87 · PR [#90](https://github.com/wwwchangjin/campus-lost-found-system/pull/90)，关联 #85、#86 | OpenAI Codex 根据迭代计划、仓库设计和合成数据辅助设计、编码与测试 | 原 PR 记录 PostgreSQL、浏览器和权限验证，补合并见 PR [#125](https://github.com/wwwchangjin/campus-lost-found-system/pull/125)。PR [#88](https://github.com/wwwchangjin/campus-lost-found-system/pull/88)、[#89](https://github.com/wwwchangjin/campus-lost-found-system/pull/89) 未单列工具使用量 |
| 12-27 徐千顺 | #91 · PR [#97](https://github.com/wwwchangjin/campus-lost-found-system/pull/97) | Codex 辅助编写与检查现场交付判定表、合成场景 | 用 X06、X08 和 HLD-02/03 反查待裁决项。批准文档入库不等于业务批准 |
| 12-27 徐千顺 | #92～96 · PR [#98](https://github.com/wwwchangjin/campus-lost-found-system/pull/98)、[#99](https://github.com/wwwchangjin/campus-lost-found-system/pull/99)、[#100](https://github.com/wwwchangjin/campus-lost-found-system/pull/100)、[#101](https://github.com/wwwchangjin/campus-lost-found-system/pull/101)、[#102](https://github.com/wwwchangjin/campus-lost-found-system/pull/102) | PR 声明 AI 辅助开发私桶、交付、重试、访问审计和恢复演练。具体工具版本与输入待本人确认 | 分别核对上传删除并发、唯一交付、重启回放、越权续传与隔离恢复。PR [#98](https://github.com/wwwchangjin/campus-lost-found-system/pull/98) 未见非作者批准，补审见 PR [#126](https://github.com/wwwchangjin/campus-lost-found-system/pull/126) |
| 12-30 王长今 | #72、#105、#106 · PR [#109](https://github.com/wwwchangjin/campus-lost-found-system/pull/109)、[#110](https://github.com/wwwchangjin/campus-lost-found-system/pull/110)、[#111](https://github.com/wwwchangjin/campus-lost-found-system/pull/111) | PR 声明 Codex 辅助核对仓库、整合规约、编写验收清单与静态检查 | 以主线、里程碑、需求编号和 API 复核。待交叉评审及正式签字 |
| 12-30 王长今 | #106 · PR [#113](https://github.com/wwwchangjin/campus-lost-found-system/pull/113)、[#114](https://github.com/wwwchangjin/campus-lost-found-system/pull/114)、[#115](https://github.com/wwwchangjin/campus-lost-found-system/pull/115) | Codex 辅助实现寻物、拾物和本人维护并编写测试。输入细节待本人核实 | 核对图片可见性、隐藏特征、版本冲突和审计回滚。原 PR 评审仍待记录 |
| 01-01 王长今 | #106、#22 · 拾物公开策略（依赖 #128） | Codex 对照仓库需求、接口和合成样例，同步文档、实现发布判定与前端提示并补充测试 | 已自动检查契约和文档，开关、特征重合与带图隔离待人工交叉复核。正式政策仍待 TBC-11 确认 |
| 12-30 孟圣雨 | #107、#108 · PR [#112](https://github.com/wwwchangjin/campus-lost-found-system/pull/112)、[#116](https://github.com/wwwchangjin/campus-lost-found-system/pull/116) | [PR #112 的原始登记](https://github.com/wwwchangjin/campus-lost-found-system/blob/b1fc9ca84687a56b1cb30dfe61a990c1cce7d424/docs/process/ai-usage-log.md)列出 DeepSeek Harness、SRS、矩阵、迭代计划、API、ER 和现有代码。辅助测试计划、用例、检索页面与测试 | 本行仅索引原条目。保留作者自查原文，合并后不重复统计。Mock 页面验证与真实后端联调分列 |
| 12-30 徐千顺 | #87、#92 · PR [#125](https://github.com/wwwchangjin/campus-lost-found-system/pull/125)、[#126](https://github.com/wwwchangjin/campus-lost-found-system/pull/126) | Codex 比对 Git 历史、PR 目标、审查和 CI，创建面向 main 的补合并 PR | 核对原始提交仍可追溯。等待非作者评审、主线核对与真实验收 |
| 12-30 徐千顺 | #122 · PR [#127](https://github.com/wwwchangjin/campus-lost-found-system/pull/127) | Codex 根据 FR-23、既有会话和合成账号实现角色快照、本人判断，补撤权与 IF-01 故障测试 | PostgreSQL 后端 11 项、前端 3 项、HTTPS 2 项通过。未接真实身份源。见 [CI](https://github.com/wwwchangjin/campus-lost-found-system/actions/runs/52748293183) |
| 12-30 徐千顺 | #123 · PR [#128](https://github.com/wwwchangjin/campus-lost-found-system/pull/128) | Codex 对照 PR [#104](https://github.com/wwwchangjin/campus-lost-found-system/pull/104)、[#113](https://github.com/wwwchangjin/campus-lost-found-system/pull/113)、[#101](https://github.com/wwwchangjin/campus-lost-found-system/pull/101) 和 API 45～47，整合冲突、统一文件分派，保留逐次授权与审计 | PostgreSQL 与 SeaweedFS 后端 28 项、前端 3 项、HTTPS 3 项通过。核验授权为合成投影。见 [CI](https://github.com/wwwchangjin/campus-lost-found-system/actions/runs/52748315676) |
| 12-30～31 徐千顺 | #119、#120 · PR [#132](https://github.com/wwwchangjin/campus-lost-found-system/pull/132)、[#133](https://github.com/wwwchangjin/campus-lost-found-system/pull/133) | Codex 根据 SRS、API、架构、迁移和容器配置辅助编写两份分册、四张可编辑图及预览 | 逐项比对 XML、图文、22 个本地链接、端口和差异，检查 SVG 渲染。正式评审待 #105 |
| 12-31 徐千顺 | #124 · PR [#134](https://github.com/wwwchangjin/campus-lost-found-system/pull/134) | Codex 根据现有工作流和测试报告完善检查、编写 PR 模板 | 构造失效链接、未闭合围栏、漏测、跳过、缺覆盖报告等样例，验证失败路径。60% 阈值待联审 |
| 12-30～31 徐千顺 | #121、#123 · 本次登记与临时联调 | Codex 核对组内 PR、审查记录并生成评审草稿。在隔离工作树组合 PR [#127](https://github.com/wwwchangjin/campus-lost-found-system/pull/127)、[#128](https://github.com/wwwchangjin/campus-lost-found-system/pull/128)、[#114](https://github.com/wwwchangjin/campus-lost-found-system/pull/114)、[#115](https://github.com/wwwchangjin/campus-lost-found-system/pull/115)、[#116](https://github.com/wwwchangjin/campus-lost-found-system/pull/116) 的代码，处理冲突后增加清除 Cookie 的跨页面测试 | 组合版本本地 34 项后端、7 项前端、6 项浏览器通过，含 1 项 Mock。合成数据发布后匿名检索和详情走真实 API。非永久主线结果，独立验收待执行 |

**待成员核实。** 宋新悦的 #103、#117 目前以 PR [#104](https://github.com/wwwchangjin/campus-lost-found-system/pull/104)、[#118](https://github.com/wwwchangjin/campus-lost-found-system/pull/118) 作为设计和实现依据。未据分支名推断 AI 使用。由本人补充是否使用、工具、输入、修改理由与复核证据。其他未声明的历史任务同样处理。个人平时作业与小组项目统计分开。

### 人工审核证据

以下均为 GitHub 记录中的非作者 Approve。审核人未在批准正文写明对 AI 产物的逐项取舍，理由仍由当事人补记。CI、自动检查、作者自查和未发布的评审草稿不能替代批准。

| 对象 | 核验人及批准日期 | 记录与范围 | 待补证据 |
|---|---|---|---|
| 架构与细化 | wwwchangjin，12-17、12-22 | [PR #67 批准](https://github.com/wwwchangjin/campus-lost-found-system/pull/67#pullrequestreview-6386677206)、[PR #73 批准](https://github.com/wwwchangjin/campus-lost-found-system/pull/73#pullrequestreview-6459870239) | 具体取舍及正式评审 |
| 身份设计与工程 | wwwchangjin，12-30 | [PR #88 批准](https://github.com/wwwchangjin/campus-lost-found-system/pull/88#pullrequestreview-6557690744)、[PR #89 批准](https://github.com/wwwchangjin/campus-lost-found-system/pull/89#pullrequestreview-6557697877) | 作者确认辅助范围 |
| 身份实现 | wwwchangjin，12-30 | [PR #90 批准](https://github.com/wwwchangjin/campus-lost-found-system/pull/90#pullrequestreview-6557705846)，目标为工程分支 | PR [#125](https://github.com/wwwchangjin/campus-lost-found-system/pull/125) 的独立评审及主线结果 |
| 交付契约建议 | wwwchangjin，12-30 | [PR #97 批准](https://github.com/wwwchangjin/campus-lost-found-system/pull/97#pullrequestreview-6557710878) | #91 裁决及签字 |
| 本周其余工作 | 待实际审核人登记 | 复核记录按最终提交号填写 | 选择保留、修改或拒绝的理由及相应差异 |

### 后续登记模板

每项工作沿用同一条目更新，不因同一任务重跑 CI 重复计数。先在 PR 说明使用情况，作者提交自查记录，非作者在 Review 留下结论，再由台账维护人核对链接。

| 日期、成员、Issue、PR、提交 | 工具或未使用、脱敏输入、辅助范围 | 人工复核、修改前后差异及理由 | 验证命令、结果和未覆盖项 | 审核人、日期、Review 与合并证据 |
|---|---|---|---|---|
| 待填 | 不写口令、令牌、真实身份信息、原始访谈或证据材料 | 由实际作者和审核人分别填写 | 失败和未执行项保留 | 未审保持待审 |

## 第13周收尾与第14周交接

| 项目 | 记录 |
|---|---|
| 关联 | [#62](https://github.com/wwwchangjin/campus-lost-found-system/issues/62)，承接 #59、#60，参照 #58 评审。历史声明保留在 [SRS 附录 C](../requirements/srs-v3.0.md) |
| 工具与输入 | OpenAI Codex，配合 Git、GitHub、PowerShell、Python、pypdf。输入为任务要求、课程材料、仓库需求文档、模型及协作记录。未打开原始访谈附件 |
| 参与范围 | 辅助抽取条目、比对模型和评审、局部修订 SRS、编制规约与矩阵、整理争议、拟定设计输入和技术选型文本、执行静态检查与提交操作。新增初稿由工具起草，未统计全组投入比例 |
| 复核方法 | 王长今逐项核对优先级、引用、现场核验与争议边界。非作者按 UC-07/10/11 反查 AC 和图源，比对 #58 最新修改。架构负责人验证选型可实施性并记录本人判断 |
| 人工关卡 | 需求范围、学校制度、架构决定、正式 API 契约、评审签字与合并放行由人负责。未将模型关联或检查结果当作业务测试、批准或签字 |

## 2026-12-15 文档一致性复核

经王长今复核结果之后，由 Codex 对 #63 的 25ec504 版本及关联文档进行复核。核验 11 个已合并 PR 的批准记录，复算调研报告公开汇总比例，逐项核对需求与追溯编号，并检查交付、争议与授权边界。已修正旧版文档状态和检索成功率遗漏，详见[复核记录](../requirements/requirements-analysis-specification.md#6-评审记录)。未代填组员评审、需求批准或课堂签字。

## 2026-12-16 评审修订

Codex 对照 #63 的评审意见、#58 合并提交及 #65 的 API 草稿，更新来源与矩阵入口，细化交付守卫、材料逐次访问、点位分权及 X03、X09、X12 的引用。核对范围限于文档，不代表运行验证或人工批准。

## 2026-12-30 测试文档与 M1-04 前端（孟圣雨）

| 项目 | 记录 |
|---|---|
| 关联 | [#107](https://github.com/wwwchangjin/campus-lost-found-system/issues/107)（测试计划与用例库）、[#108](https://github.com/wwwchangjin/campus-lost-found-system/issues/108)（M1-04 检索/详情页面）；承接 #62、#77/#81、#84 等 |
| 工具与输入 | DeepSeek Harness 编码助手；输入为任务要求、SRS v3.0（25 FR/12 NFR/78 AC）、追溯矩阵 v1、迭代计划 v0.1、API v1.2/OpenAPI、ER v1.0、现有代码与 CI；未使用真实个人信息、密钥或访谈原始材料 |
| 参与范围 | 辅助起草测试计划与测试用例库初版（AC 编号映射、M1 详细用例、M2/M3 规划、NFR 验证方法）；辅助编写 M1-04 公开检索/详情前端与纯逻辑测试初稿；辅助检查文档链接与表格格式 |
| 复核方法 | 孟圣雨逐条核对 FR/US/UC/AC/NFR 编号、阈值（1000 条/P95≤3 s、覆盖率 60% 等标为拟议）、环境命令与通过标准；不把 AI 输出当作测试结果；代码与文档由非作者评审（待记录实际 Review 结论） |
| 人工关卡 | 测试范围、优先级、通过标准、用例取舍、阈值变更、缺陷定级与合并由人确认；未执行项保持“待执行/待展开”；当前测试计划、用例库与前端代码均为待评审初稿 |

## 人工审核记录

| 对象 | 核验人及日期 | 采纳、修改或拒绝的具体理由 | 证据 |
|---|---|---|---|
| SRS、分析规约、冲突表、矩阵 | 待复核 | 待填 | 待关联实际 Review |
| 设计输入与技术选型 | 待复核 | 待填 | 待关联设计评审及 ADR |
| 测试计划、测试用例库 v0.1 | 孟圣雨（起草自查）2026-12-30；非作者评审待填 | AI 辅助起草后人工核对 AC 编号、阈值与环境命令；未执行测试，不把草案写成通过 | Issue #107 / 待关联 PR |
| M1-04 公开检索/详情前端与测试 | 孟圣雨（代码自查）；非作者评审待填 | AI 辅助初稿；人工核对路由/权限/字段与依赖；联调/自测记录见 Issue #108 / PR | Issue #108 / 待关联 PR |

后续由实际审核人记录处理前后差异及提交链接，供期末使用报告核查。

## 第 16 周交叉评审与建模修订 · 2026-12-31

徐千顺使用 Codex 对照需求、API、ER 设计和提交差异复核评审草稿，授权以普通评论提交。以下链接记录 AI 辅助意见，批准、要求修改及签字由本人另行决定。

- 计划、规约、验收与测试 [#109](https://github.com/wwwchangjin/campus-lost-found-system/pull/109#pullrequestreview-6574271669)、[#110](https://github.com/wwwchangjin/campus-lost-found-system/pull/110#pullrequestreview-6574271970)、[#111](https://github.com/wwwchangjin/campus-lost-found-system/pull/111#pullrequestreview-6574272199)、[#112](https://github.com/wwwchangjin/campus-lost-found-system/pull/112#pullrequestreview-6574344029)。核对主线进度、授权响应、材料访问和覆盖率证据。
- 发布、维护与检索 [#113](https://github.com/wwwchangjin/campus-lost-found-system/pull/113#pullrequestreview-6574322529)、[#114](https://github.com/wwwchangjin/campus-lost-found-system/pull/114#pullrequestreview-6574322946)、[#115](https://github.com/wwwchangjin/campus-lost-found-system/pull/115#pullrequestreview-6574323287)、[#116](https://github.com/wwwchangjin/campus-lost-found-system/pull/116#pullrequestreview-6574323651)。核对分支冲突、文件路由、私有特征、审计回滚与时效提示。

[建模修订 #136](https://github.com/wwwchangjin/campus-lost-found-system/issues/136) 由 Codex 辅助整理 #18、#56 的后续意见并同步图源。依据现行审批流程，处理时间在申请阶段留空，通过或驳回后必填。已自动核对两处变更的图源、SVG 内嵌模型及可见标签。人工交叉评审待完成，采纳情况和理由以关联 PR 的实际记录为准。

## M1 接口、追溯与验收准备 · 2027-01-01

王长今负责 [#106](https://github.com/wwwchangjin/campus-lost-found-system/issues/106) 与 [#72](https://github.com/wwwchangjin/campus-lost-found-system/issues/72)。使用 Codex 对照仓库代码、合成样例、PR 状态与主线 CI 汇总，补录本人列表、状态约束和实现追溯，编写[验收记录](../testing/m1-acceptance.md)。自动校验 OpenAPI、端点索引及链接。非作者复核和真实页面联调结果待登记。


### 2027-01-02 · M1 集成验收证据更新

Codex 根据 #108、#121、#140、主线 006c2df 的 CI 和合成测试用例，整理[验收记录](../testing/m1-acceptance.md)及[追溯矩阵](../requirements/traceability-matrix-v1.md#m1-coverage)。本地复跑前端单测、构建和 Chrome、Edge 模拟页面用例。未提供真实材料，未代填人工采纳理由。作者自查、非作者复核及采纳理由待实际审核人登记，正式签字另记。
