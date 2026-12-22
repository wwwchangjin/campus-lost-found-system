# 校园失物招领与暂存认领系统需求分析规约

编制与维护 王长今（项目经理、需求分析师） · 2026-12-16 · 第13周内容复核完成 · 已定稿

## 1. 目的与边界

本规约将需求来源、业务路径、分析模型和验收入口串联，供评审人沿同一物品检查事实、权限和异常处理。需求依据为[调研报告](../research/research-report.md)汇总、[用户故事](user-stories-v0.2.md)、[用例](use-cases.md)与 [SRS v3.0](srs-v3.0.md)；[第11周检查](https://github.com/wwwchangjin/campus-lost-found-system/blob/d9f81b6a4e2e83c3a829f2db7369855c7d1f9629/docs/week11-requirements-review.md)仅供回查。新业务裁决按[变更流程](../process/change-management.md)登记。

系统记录信息发布、实际接收、人工核验和实物交付。学校管理部门确认点位、权限和制度，暂存点负责线下保管，失主与拾得者可以是同一账户在不同事件中的身份。R1 访客只读公开内容，R2 师生处理本人事务，R3 工作人员按点办理，R4 管理员负责授权、治理和异常复核。管理员不代替工作人员交付。边界外的七类事项见 SRS §1 的 OOS-01～07。

## 2. 用例与场景走查

[用例图](use-case-diagram.md)及[场景正文](use-cases.md)列出 25 项，其中 UC-12、UC-23、UC-24 是非功能型用例。走查时先关闭在线认领与通知，再检查扩展路径，避免把可选能力用作核心流程的前提。

| 入口 | 正常结果 | 分支与核对证据 |
|---|---|---|
| UC-01～05、16、17 | 寻物、招领独立发布，公开查询只展示白名单字段，拾得者查核实点位 | 未接收不给领取地点。已下架不允许本人改写。线索不改变归属。D01～03、D13、S03 |
| UC-06、07、08、21 | R3 实际收物后登记，R2 查本人回执，R3 按编号查库存及经手链 | 无招领帖也能登记。并发换号只产生一笔接收，失败不显示成功。D04/05、S01 T1 |
| UC-09、10、12、23 | 先给证明指引，按本点权限查看材料，人工决定并记理由 | 无在线申请仍可办理。自审、越权及审计失败分别拒绝。D06/10、AC-10-1～4 |
| UC-11 | 核验后现场交付，留下唯一有效交付和经手事实 | 与争议发起或另一交付并发时重新检查，失败者不得覆盖。D07、S01 T4/T7 |
| UC-14、15、18～20 | 经批准才受理在线申请、追加补证、展示进度或启动争议复核和处置 | 存在未结争议时阻断交付，解除冻结后复查其余守卫。裁定、补证或处置申请本身不等于已领取。D06/08/09、S01/02 |
| UC-13、22、25 | 管理员可直接核查。获批通知只反映事实 | 举报入口另审，恢复需核原状态。外发失败不改变核验和交付。D11/12 |
| UC-24 | 以发布、检索、详情任务测量响应与易用性 | 按 SRS §9.2 记录环境、样本、分位数和完成率，尚无测试结论 |

## 3. 分析类与协作

按[类图源文件](../../models/class/class-diagram.drawio)、[SVG](../../models/class/class-diagram.svg)及[命名约定](../process/uml-modeling-conventions.md)清点 17 个实体。以下按职责分组，供核对 CRC 卡使用。

| 主责对象 | 协作及责任终点 |
|---|---|
| E-01 账户、E-02 角色、E-17 审计 | 确定操作身份和权限，记录敏感访问、授权及业务操作。审计与实物经手分开 |
| E-03 寻物、E-04 招领、E-15 线索、E-16 举报与处置 | 维护公开内容、线索归属和治理历史。下架不变更保管事实 |
| E-05 暂存点、E-06 暂存登记、E-11 经手 | 点位提供服务信息，登记标识实物，经手记录追加交接过程 |
| E-07 申请、E-08 证据、E-09 审核、E-10 交付 | 允许历次补证和决定，一物至多一次有效交付。现场无申请的审核关联待解决 |
| E-12 争议、E-13 逾期处置、E-14 通知 | 争议冻结交付，处置保留依据，投递按接收人、事件、渠道区分 |

顺序图中的 WebUI、WorkbenchUI 是边界对象，业务服务协调权限和状态，外部消息服务属于系统外部。上述对象不计入 17 个实体。[#58](https://github.com/wwwchangjin/campus-lost-found-system/pull/58) 已合入 main（[394b004](https://github.com/wwwchangjin/campus-lost-found-system/commit/394b0041f675a269db69cb3a3fdd94cd68084b76)）。D01～D13 分别维护独立 Mermaid 源文件，见[顺序图索引](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams.md)。

## 4. 状态与约束

[状态模型](../../models/state/README.md)的三份源文件都从初始节点出发。按图上有向边，S01 四个、S02 五个、S03 三个业务状态均可到达。该结论不保证关闭开关后仍可进入候选分支。

- [S01](../../models/state/S01-custody-record.mmd) 从接收入库开始。争议可维持或裁定回库。已领取、已处置为业务终态，重复请求只拒绝，图中的自环不允许重开。
- [S02](../../models/state/S02-claim-application.mmd) 从待审核开始，需补充可追加后回待审。通过、不通过、已失效无正常出边。超期守卫须服从获批配置，裁定改写终态仍有冲突。
- [S03](../../models/state/S03-found-item-visibility.mmd) 从校验发布开始，待核实、下架和恢复均属可见性变化，无不可逆终态。另有寻物和争议两张文字转换表。

## 5. 追溯、风险及课程缺件

[矩阵 v1](traceability-matrix-v1.md)可从需求查到 AC 和模型，也可从模型反查需求。[一致性表](../reviews/model-consistency.md)列出局部阻塞和处理建议。优先走查无申请审核、并发交付及争议裁定，避免无处保存核验结果、重复交付或覆盖终态。其余草图按[设计输入](../design/design-input-v0.1.md)并行。

| 课程检查 | 仓库证据与补齐动作 |
|---|---|
| 至少 15 类、2 个关键类状态图 | 已找到 17 类、3 个独立状态源。仍需复核多重性及守卫 |
| 至少 3 个细化用例及相应活动图 | [活动图索引](../../models/activity/README.md)及 A01～A03 独立 Mermaid 源已随 [#78](https://github.com/wwwchangjin/campus-lost-found-system/pull/78) 入库；A01 覆盖 UC-06/07、A02 覆盖 UC-10/12、A03 覆盖 UC-11。宋新悦负责活动分支复核；D06 三决定留痕缺口仍待修订 |
| CRC 卡 | [17 张 CRC 卡](../../models/class/crc-cards.md)与活动图原稿由孟圣雨补交（历史本地提交 `2a0f6a0`，现由 [#78](https://github.com/wwwchangjin/campus-lost-found-system/pull/78) 合并入库）。徐千顺复核职责与协作；源文件齐备不代表签字完成 |
| 模型入库和签字 | 类图、状态源已合并。顺序图修订已合并，遗留分支另行补图，矩阵和规约待签字。王长今在 #62 核对证据后更新记录 |

## 6. 评审记录

2026-12-16 按 [#63 评审意见](https://github.com/wwwchangjin/campus-lost-found-system/pull/63#pullrequestreview-6363783457) 复核顺序图来源与设计输入。材料访问采用逐次鉴权和审计，点位维护与核实分权，通知粒度按 X12 跟进。

### 6.1 已核验的组内文档评审

下表按已合并 PR 的批准记录登记。评审人对应原提交，本轮状态说明的修订另见 [#63](https://github.com/wwwchangjin/campus-lost-found-system/pull/63)。

| 交付物 | 已合并 PR | 批准账户 |
|---|---|---|
| 调研计划、竞品分析、调研报告 | [#3](https://github.com/wwwchangjin/campus-lost-found-system/pull/3)、[#5](https://github.com/wwwchangjin/campus-lost-found-system/pull/5)、[#7](https://github.com/wwwchangjin/campus-lost-found-system/pull/7) | 依次为 Ventiwine、sxy0616、wwwchangjin |
| 故事、用例场景、用例图 | [#12](https://github.com/wwwchangjin/campus-lost-found-system/pull/12)、[#14](https://github.com/wwwchangjin/campus-lost-found-system/pull/14)、[#18](https://github.com/wwwchangjin/campus-lost-found-system/pull/18) | 依次为 Ventiwine、wwwchangjin、sxy0616 |
| 顺序图初版、状态图修订、类图及建模约定修订 | [#48](https://github.com/wwwchangjin/campus-lost-found-system/pull/48)、[#54](https://github.com/wwwchangjin/campus-lost-found-system/pull/54)、[#56](https://github.com/wwwchangjin/campus-lost-found-system/pull/56) | 依次为 74tutututu、wwwchangjin、sxy0616。[#58](https://github.com/wwwchangjin/campus-lost-found-system/pull/58) 由 74tutututu 批准后合并，仍需跟进评审中保留的业务分支 |
| SRS 升级与模型同步、矩阵 v0 | [#52](https://github.com/wwwchangjin/campus-lost-found-system/pull/52)、[#60](https://github.com/wwwchangjin/campus-lost-found-system/pull/60) | Ventiwine。v0 页首记录的是提交前阶段，当前追溯使用 v1 |

### 6.2 本轮内容复核

2026-12-15，按 [#62](https://github.com/wwwchangjin/campus-lost-found-system/issues/62) 检查 [25ec504](https://github.com/wwwchangjin/campus-lost-found-system/commit/25ec5046a81467371910e6c77d5b59657f2a7e0d) 的文档及引用。执行方式见[台账](../process/ai-usage-log.md)。结论仅适用于文档一致性和设计准备。

| 对象 | 核对结果 | 处理结论 |
|---|---|---|
| 调研与证据 | 两份问卷 32 + 25 = 57。报告中 95 处“人数（比例）”按 57 为分母复算，与一位小数展示相符。审核倾向 55/57 包含 8 人主张按价值或类型决定 | 可引用汇总，不能推导为全校统一审核制度。未核验原始问卷或访谈 |
| SRS、故事、用例、矩阵 v1 | 25 组同号映射，78 条 AC，90 个 BR，12 条 NFR。FR-24 为 P0，US-24 为 P1 | 保留差异 X19。检索验证补回成功率 100% 的拟议判据，不能只记录 95 次达标 |
| 规约与 19 项一致性问题 | 按关闭在线申请、并发交付、争议维持三条路径核查。证据与审核依赖申请，交付复查及终态处理仍有缺口 | X06、X08、X09 限制相应设计定稿。其余问题随模型修改、业务授权或详细设计逐项处理 |
| 设计输入、技术选型 | 三个设计方向可共用已入库、已领取与已处置含义。邮件适配器已有设计方向，真实服务授权尚无证据 | 可画草图。外发默认关闭，核心流程独立运行。架构决定和正式契约由负责人签署 |
