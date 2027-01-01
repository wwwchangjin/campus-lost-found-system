# 校园失物招领与暂存认领系统

[开发环境与测试指南](deploy/README.md) · 本地启动 `bash scripts/dev.sh up`

一个面向高校师生的校园失物招领与暂存认领系统，旨在解决校园失物信息分散、查询不便、物品管理不规范以及认领流程不透明等问题。

## 一、项目简介

在校园日常生活中，学生和教职工经常会遇到物品遗失或拾得他人物品的情况。目前，失物信息主要通过微信群、QQ 群、校园论坛以及线下失物招领点进行传播和管理，存在信息分散、更新不及时、查找效率低、认领流程不统一等问题。

本项目计划建设一个统一的校园失物招领与暂存认领平台，为失主、拾得者和暂存点工作人员提供信息发布、物品查询、暂存管理和认领核验等服务。

## 二、项目建设目标

1. **统一信息发布：** 提供寻物信息和拾物招领信息的统一发布入口。
2. **提高查找效率：** 支持按照物品类别、时间、地点和关键词检索失物信息。
3. **规范暂存管理：** 实现物品登记、分类、编号和暂存状态管理。
4. **规范认领流程：** 通过归属证明和工作人员审核降低冒领风险。
5. **保障信息安全：** 保护用户个人信息，区分公开信息与内部核验材料。
6. **实现流程追踪：** 记录物品接收、保管、审核和交付等关键业务环节。

## 三、主要用户角色

| 用户角色 | 主要职责 |
|---|---|
| 失主 | 发布寻物信息、查询招领信息、提交认领申请 |
| 拾得者 | 发布拾物信息、联系或移交暂存点 |
| 暂存点工作人员 | 登记物品、管理库存、核验认领、确认交付 |
| 系统管理人员 | 管理用户权限、处理异常情况、维护系统运行 |

## 四、项目团队及总体分工

本项目由四名成员共同完成，所有成员均参与系统开发，同时根据各自承担的岗位职责分工协作。

| 成员 | 项目角色 | 主要职责 |
|---|---|---|
| 王长今 | 项目经理、需求分析师、开发工程师 | 负责项目整体规划与进度协调、需求调研与分析、需求文档编写，同时参与系统功能开发 |
| 徐千顺 | 架构/设计工程师、开发工程师、AI 使用负责人 | 负责系统架构与技术方案设计、AI 工具使用与管理，同时参与系统功能开发 |
| 宋新悦 | 架构/设计工程师、开发工程师 | 参与系统架构设计、模块设计与技术方案制定，负责相关功能开发 |
| 孟圣雨 | 开发工程师、测试/质量工程师 | 参与系统功能开发，负责测试计划、测试用例、功能验证及软件质量检查 |

**团队协作原则：**

- 全体成员共同参与项目开发与技术讨论。
- 根据项目阶段和具体任务，通过 GitHub Issues 分配工作。
- 各成员对自己负责的任务进行开发和提交。
- 通过 Pull Request（PR）进行代码及文档审核。
- 通过交叉 Review 保证提交质量，避免个人提交未经检查直接进入主分支。

以上为项目总体分工，具体任务以 GitHub Issues 中的分配情况为准。

## 五、项目协作与 GitHub 工作流

项目使用 GitHub 进行版本控制、任务管理和团队协作。

### 1. 分支管理

项目采用 `main` 作为主分支，并按照任务类型创建工作分支。

| 分支前缀 | 用途 | 示例 |
|---|---|---|
| `docs/` | 文档编写与修改 | `docs/research-report` |
| `feature/` | 新功能开发 | `feature/lost-item-publish` |
| `fix/` | Bug 修复 | `fix/claim-validation` |
| `test/` | 测试相关工作 | `test/claim-workflow` |

任务完成并合并后，分支可以保留，不强制删除。

### 2. 标准协作流程

每项工作原则上按照以下流程进行：

1. 创建 GitHub Issue，明确任务内容和验收标准。
2. 根据 Issue 创建对应的工作分支。
3. 在工作分支上完成开发或文档修改。
4. 提交 Commit，并关联对应 Issue。
5. 创建 Pull Request，说明本次修改内容。
6. 邀请其他成员进行 Code Review 或文档 Review。
7. 审核通过后合并到 `main` 分支。

### 3. 代码与文档管理

- `main` 分支作为项目稳定版本。
- 禁止绕过分支保护规则直接向 `main` 推送。
- 所有正式修改通过 Pull Request 合并。
- 每个任务尽量对应明确的 Issue 和提交记录。

## 六、项目文档

从[项目文档导航](docs/README.md)进入，按类型查看资料、当前工作版本与历史来源。

| 分类 | 主要入口 |
|---|---|
| 调研资料 | [调研计划](docs/research/research-plan.md)、[调研报告](docs/research/research-report.md)、[竞品分析](docs/research/competitive-analysis.md)与访谈原始记录 |
| 当前需求 | [需求分析规约](docs/requirements/requirements-analysis-specification.md)、[SRS v3.0](docs/requirements/srs-v3.0.md)、[追溯矩阵 v1](docs/requirements/traceability-matrix-v1.md) |
| 设计文档 | [概要设计规约（整合评审稿）](docs/design/overview-design-specification.md)、[设计输入](docs/design/design-input-v0.1.md)、[架构设计](docs/design/architecture-design.md)、[API v1.3 候选稿](docs/design/api-design.md)、[OpenAPI](docs/design/api/README.md)、[数据库设计](docs/design/er-design.md)与 ADR |
| 模型图源 | [模型导航](models/README.md)：类图、CRC 卡、活动图、状态图、顺序图、系统架构图、ER 图 |
| 评审与流程 | [模型一致性](docs/reviews/model-consistency.md)、[需求变更流程](docs/process/change-management.md)、[建模约定](docs/process/uml-modeling-conventions.md)、[AI 台账](docs/process/ai-usage-log.md)、[迭代计划 v0.3](docs/process/iteration-plan.md) |
| 历史资料 | [固定 Git 历史入口](docs/archive/README.md)，旧副本不与当前工作文件并列维护 |

版本号与评审状态以各文档原文为准；课程个人作业位于 `homework/`。


## 七、项目开发计划

项目按照软件工程课程设计的阶段要求逐步推进：

1. 项目启动与需求调研
2. 用户故事整理与需求分析
3. 用例建模与软件需求规约（SRS）
4. 系统架构与详细设计
5. 系统功能开发与迭代
6. 软件测试与质量验证
7. 系统集成、验收与项目总结

[M1 验收记录](docs/testing/m1-acceptance.md)汇总主线测试证据和待复测项。具体里程碑、分工和验收见 [迭代计划 v0.3](docs/process/iteration-plan.md)。实际进度以课程教学安排和团队执行情况为准。

---

**项目名称：** 校园失物招领与暂存认领系统

**项目仓库：** [campus-lost-found-system](https://github.com/wwwchangjin/campus-lost-found-system)

**开发团队：** 王长今、徐千顺、宋新悦、孟圣雨