# AI 使用台账

需求文档维护 王长今 · 组内 AI 使用负责人按 [README](../../README.md) 登记 · 2026-12-15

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

## 人工审核记录

| 对象 | 核验人及日期 | 采纳、修改或拒绝的具体理由 | 证据 |
|---|---|---|---|
| SRS、分析规约、冲突表、矩阵 | 待复核 | 待填 | 待关联实际 Review |
| 设计输入与技术选型 | 待复核 | 待填 | 待关联设计评审及 ADR |

后续由实际审核人记录处理前后差异及提交链接，供期末使用报告核查。

## 第 16 周交叉评审与建模修订 · 2026-12-31

徐千顺使用 Codex 对照需求、API、ER 设计和提交差异复核评审草稿，授权以普通评论提交。以下链接记录 AI 辅助意见，批准、要求修改及签字由本人另行决定。

- 计划、规约、验收与测试 [#109](https://github.com/wwwchangjin/campus-lost-found-system/pull/109#pullrequestreview-6574271669)、[#110](https://github.com/wwwchangjin/campus-lost-found-system/pull/110#pullrequestreview-6574271970)、[#111](https://github.com/wwwchangjin/campus-lost-found-system/pull/111#pullrequestreview-6574272199)、[#112](https://github.com/wwwchangjin/campus-lost-found-system/pull/112#pullrequestreview-6574344029)。核对主线进度、授权响应、材料访问和覆盖率证据。
- 发布、维护与检索 [#113](https://github.com/wwwchangjin/campus-lost-found-system/pull/113#pullrequestreview-6574322529)、[#114](https://github.com/wwwchangjin/campus-lost-found-system/pull/114#pullrequestreview-6574322946)、[#115](https://github.com/wwwchangjin/campus-lost-found-system/pull/115#pullrequestreview-6574323287)、[#116](https://github.com/wwwchangjin/campus-lost-found-system/pull/116#pullrequestreview-6574323651)。核对分支冲突、文件路由、私有特征、审计回滚与时效提示。

[建模修订 #136](https://github.com/wwwchangjin/campus-lost-found-system/issues/136) 由 Codex 辅助整理 #18、#56 的后续意见并同步图源。依据现行审批流程，处理时间在申请阶段留空，通过或驳回后必填。已自动核对两处变更的图源、SVG 内嵌模型及可见标签。人工交叉评审待完成，采纳情况和理由以关联 PR 的实际记录为准。
