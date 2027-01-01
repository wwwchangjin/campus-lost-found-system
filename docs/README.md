# 项目文档导航

按资料用途查找文件；当前工作入口与历史版本分开。文档在此列出不表示已批准需求或签署基线，具体版本与评审状态以各文档原文为准。

优先阅读：[需求分析规约](requirements/requirements-analysis-specification.md) → [SRS v3.0](requirements/srs-v3.0.md) → [追溯矩阵 v1](requirements/traceability-matrix-v1.md) → [设计输入](design/design-input-v0.1.md)。模型源文件统一从[模型导航](../models/README.md)进入。

第 16 周联审从[详细设计规约（整合评审稿）](design/detailed-design-specification.md)进入，核对身份、交付两个核心构件及待补证据。

```text
docs/
├── research/       调研计划、报告、竞品分析与原始访谈
├── requirements/   当前需求、用户故事、用例与追溯矩阵
├── design/         概要与详细设计、接口、数据库、技术选型与 ADR
├── reviews/        当前模型一致性问题
├── process/        迭代计划、需求变更、建模约定与 AI 使用记录
├── testing/        测试计划、测试用例与验证记录
└── archive/        历史版本入口（原文从 Git 固定提交回查）
```

## 调研资料

| 文档 | 用途 |
|---|---|
| [需求调研计划](research/research-plan.md) | 调研对象、方法、安排与访谈提纲 |
| [需求调研报告](research/research-report.md) | 调研结果、问题与需求依据 |
| [竞品分析](research/competitive-analysis.md) | 外部系统的方案参照 |
| [失主访谈 1](research/interviews/访谈记录_失主1.docx)、[访谈 2](research/interviews/访谈记录_失主2.docx)、[访谈 3](research/interviews/访谈记录_失主3.docx) | 原始访谈记录 |
| [暂存管理人员访谈 M01–M04](research/interviews/暂存管理人员访谈记录_M01-M04.docx) | 原始管理人员访谈记录 |

## 当前需求

| 文档 | 用途与版本关系 |
|---|---|
| [需求分析规约](requirements/requirements-analysis-specification.md) | 需求、模型、验收入口与评审记录的总览 |
| [SRS v3.0](requirements/srs-v3.0.md) | 当前需求规格工作文件，保持原文中的草稿与待确认边界 |
| [用户故事 v0.2](requirements/user-stories-v0.2.md) | 当前 25 条用户故事；替代 v0.1 初稿 |
| [用例场景](requirements/use-cases.md) | UC 编号、主流程、备选及异常描述 |
| [用例图说明](requirements/use-case-diagram.md) | [SVG 预览](requirements/use-case-diagram.svg)与[可编辑 PPTX](requirements/use-case-diagram.pptx)的入口；两者用途不同，均保留 |
| [需求追溯矩阵 v1](requirements/traceability-matrix-v1.md) | 当前唯一追溯明细维护入口；v0 仅保留历史回查 |

## 设计文档

| 文档 | 用途 |
|---|---|
| [概要设计规约（整合评审稿）](design/overview-design-specification.md) | 架构、ER、API 统一入口及联审清单 |
| [设计输入 v0.1](design/design-input-v0.1.md) | 设计依据、范围与跨成员交接约束 |
| [技术选型](design/technical-options.md) | 技术方案与取舍 |
| [概要架构设计](design/architecture-design.md) | 模块、部署与关键架构方案 |
| [M1-01 身份与权限构件设计](design/m1-identity.md) | 认证、授权、审计及协作边界 |
| [M1-02 发布与本人维护联调清单](design/m1-posts.md) | 寻物、拾物、本人维护的输入、异常和验收场景 |
| [ADR-0001](design/adr/0001-modular-monolith.md) | 模块化单体的架构决策记录 |
| [API 契约 v1.3 候选稿](design/api-design.md)、[OpenAPI YAML/JSON](design/api/README.md) | 48 个操作，补录本人寻物列表及状态约束，待复核 |
| [数据库设计](design/er-design.md) | ER、表结构、主外键和约束草稿 |
| [全系统数据库详细设计](design/database-detailed-design.md) | 25 表数据字典、事务与索引、迁移依赖及验收证据 |

同一工作文件按原文版本记录继续修订，不因目录整理改变方案或批准状态。

## 评审与流程

| 文档 | 用途 |
|---|---|
| [模型一致性检查](reviews/model-consistency.md) | 当前待裁决冲突及覆盖边界 |
| [M2-04 现场交付契约联审建议](design/handover-contract.md) | #91 决策表、合成场景与待裁决事项，非正式放行依据 |
| [迭代计划 v0.3](process/iteration-plan.md) | 三个里程碑、任务与 PR 进展、团队分工及验收 |
| [需求变更管理](process/change-management.md) | 正式需求变更的 Issue、PR、评审与验证流程 |
| [建模约定](process/uml-modeling-conventions.md) | 跨图命名、编号及规则 |
| [AI 使用台账](process/ai-usage-log.md) | 使用与人工复核记录，历史操作路径保留原样 |
| [需求变更 Issue 模板](../.github/ISSUE_TEMPLATE/requirement-change.md) | 提出正式需求变更时使用 |

## 测试与验证

| 文档 | 用途 |
|---|---|
| [M1 验收记录](testing/m1-acceptance.md) | 主线 CI 证据、演示与复测步骤、联合验收回填及发布条件 |
| [测试计划 v0.1](testing/test-plan.md) | 单元/集成/验收测试的范围、方法、环境、通过标准与里程碑安排 |
| [测试用例库 v0.1](testing/test-cases-v0.1.md) | M1 AC 级详细用例、M2/M3 用例编号与全量 AC 索引、技术/NFR 用例、需求编号关联 |

## 历史资料

[历史版本导航](archive/README.md)记录已被替代的用户故事 v0.1、追溯矩阵 v0、第11周检查报告，以及原 SRS 2.0 的 Git 回查入口。旧副本不与当前文档并列维护。

## 维护约定

- 当前版本放在对应业务目录，沿用原版本号和评审状态，不另建“最终版”“最终修订版”等副本。
- 明确被替代的工作副本从当前目录移除，历史导航保留固定提交链接；正式版本、原始证据及仍有用途的图源不按文件名新旧直接删除。
- 模型说明、可编辑源文件与预览图放在同一模型子目录；Mermaid 各图单独维护，说明页引用源文件，避免复制同一图块。
- 移动文件时同步相对链接及模板中的路径。指向固定提交的历史链接、历史命令和历史路径保持原义。
- 课程个人作业继续放在仓库根目录的 `homework/`，不混入需求或设计工作文档。

[返回项目首页](../README.md)
