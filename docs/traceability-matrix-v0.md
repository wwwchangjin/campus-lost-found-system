# 需求追溯矩阵 v0

**项目：** 校园失物招领与暂存认领系统
**整理：** 王长今负责，Codex 辅助
**日期：** 2026-12-03建立；2026-12-04最小同步；2026-12-11模型追溯扩展（Asia/Shanghai）
**状态：** v0 / SRS v3.0草稿模型同步；第一阶段仅本地，待用户审阅；本轮无Commit/Push/Issue/PR，需求和模型提案均未因此获批

## 1. 依据、维护与统计口径

以 [SRS v3.0 草稿](srs-v3.0.md) 的实际 FR/NFR 为索引，继承 [团队SRS 2.0（历史文件名v0.2）](https://github.com/wwwchangjin/campus-lost-found-system/blob/e2c1c52de7ea075036b4d4ad32da746adf2bae23/docs/srs-v0.2.md) §10 已有 25 行关联，在其基础上加入名称、优先级、确认状态和验证方式。本表是 v3.0 的唯一明细维护入口；v0.2 的内嵌表在上列真实 Git 提交永久链接中作为历史快照保留；当前 docs/ 仅以 srs-v3.0.md 为现行 SRS。用户已确认团队SRS 2.0即历史文件srs-v0.2.md，并非缺少另一份文件；版本称谓不替代教师评审或发布证据，见[一致性报告](week11-requirements-review.md)。

来源：[用户故事 v0.2](user-stories-v0.2.md)（PR #12 已合并）、[用例场景](use-cases.md)（PR #14 已合并）和[用例图](use-case-diagram.md)（PR #18 已合并），本轮读取main@28ce790的现行文件；模型快照及合并状态见下列来源登记。PR 合并与 APPROVED Review 不等于教师正式批准需求范围。旧的 user-stories-draft.md 及本地未跟踪 user-stories-draft-v0.2.md 只供历史对照，不作为当前映射依据。

**本轮模型来源（2026-12-11，C56/S54/Q58为本矩阵来源缩写，不是新UML元素ID）：**

| 来源缩写 | 模型/文件 | 固定提交 | 当前状态 |
|---|---|---|---|
| S54 | [state-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/28ce790cb8e0c7a9919e1c1fb4717cd6d82fff8f/models/state-diagrams.md)及[S01](../models/state-diagrams/S01-custody-record.mmd)/[S02](../models/state-diagrams/S02-claim-application.mmd)/[S03](../models/state-diagrams/S03-found-item-visibility.mmd)源码 | 28ce790cb8e0c7a9919e1c1fb4717cd6d82fff8f（PR #54 merge） | 已合并main；仍不等于学校规则批准 |
| C56 | [class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)、[SVG](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.svg)、[建模约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | f711b0e4460f22a26d6be946f1e4ab8592d844c2 | PR #56 Open/未合并；属性及关联为待评审视图，不替代本地main旧类图 |
| Q58 | [sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md)（D01～D13） | 64acff05db8b6a042bb3287553b397203a13bd98 | PR #58 Open/未合并；仅候选模型覆盖 |

同一行的E元素均取C56、状态元素取S54、顺序元素取Q58；明确写“不适用”者不算对应维度覆盖。LostItemPost/ClaimDispute只有转换表，未伪造S04/S05；表内D1～D4不能当成顺序图D01～D13。drawio的关联edge E8/E9与实体E-08/E-09不是同一编号。

- 25/25 FR 已建立实际 US/UC 关联：22/22 功能型，3/3 非功能型（FR-12/23/24）。
- 当前25个UC全部能反查FR，未关联的业务FR或UC为0；没有因同号假定关联，已逐条核对名称与场景；待协商的流程差异见第4节。
- 正式已批准需求数未获得签署证据，不统计为25条正式需求。全部仍为候选/草稿，P2共7条：FR-13/14/15/18/19/20/25。
- 12/12 NFR 有验证方式；NFR-MAINT-01 无独立US/UC，标记“不适用：过程约束”，不虚造关联。
- 原68个AC编号保留，追加10个边界AC，共78个；本次未执行软件验收，不编造TC；模型ID只取本轮实际源码，表内局部转换号与图号分开，不虚构元素。

## 2. FR ↔ US ↔ UC 双向追溯

“状态”沿用SRS第3章；所有条目前都隐含“候选，未正式批准”。从用例反查时按UC列定位本行即可。

| 需求 ID | 需求名称 | 用户故事 ID | 用例 ID | 优先级 | 确认状态 | 验收依据 | 备注 | 类图元素 | 状态图元素 | 顺序图元素 | 模型依据及状态 |
|---|---|---|---|---|---|---|---|---|---|---|---|
| FR-01 | 发布寻物信息 | US-01 | UC-01 | P0 | 候选；草稿 | AC-01-1～AC-01-3 | 保留既有证据及TBC；范围待评审 | E-01、E-03、E-17 | LostItemPost L1（原表错标FR-05，按发布语义关联，见§4.2） | D01 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D01创建LostItemPost并记发布审计；L1确为发布寻物，原追溯号待核正 |
| FR-02 | 分类检索招领信息 | US-02 | UC-02 | P0 | 候选；草稿 | AC-02-1～AC-02-3 | 保留既有证据及TBC；范围待评审 | E-02、E-04 | 不适用：只读检索，不新增状态转换 | D02 | C56未合并；Q58未合并；非批准/非实现证据。D02 search/query公开招领及字段白名单；不证明检索性能 |
| FR-03 | 查询暂存状态及领取指引 | US-03 | UC-03 | P0 | 候选；待确认（TBC-03） | AC-03-1～AC-03-5 | D02的“待核实/已登记待核实”不属S01枚举，已领取/已处置/争议展示分支未画，SRS原状态展示要求保留。 | E-04、E-05、E-06、E-02 | S01 当前保管状态（派生展示，非独立转换） | D02 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D02按登记状态读取StorageLocation；其待核实与S01枚举及终态展示有缺口 |
| FR-04 | 发布拾物信息 | US-04 | UC-04 | P0 | 候选；草稿 | AC-04-1～AC-04-2 | 保留SRS 2.0/S03/D03校验后发布；UC-04先审后发待TBC-11；创建/公开分离不预增强制流程 | E-01、E-04 | S03 P1 | D03 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D03创建已发布招领、分离私有字段；S03 P1发布校验，预审策略仍TBC-11 |
| FR-05 | 查询物品移交渠道 | US-05 | UC-05 | P1 | 候选；待确认（TBC-03） | AC-05-1～AC-05-3 | 查询移交渠道不等于寻物维护；LostItemPost L1～L4的FR-05/UC-05错号不按同号迁移。 | E-05 | 不适用：暂无StorageLocation状态机；LostItemPost L1～L4误标FR-05不得混入 | D03 | C56未合并；Q58未合并；非批准/非实现证据。D03 list已核实且接收暂存的点；无已核实点给待核实提示 |
| FR-06 | 查看移交接收结果 | US-06 | UC-06 | P1 | 候选；待验证（TBC-04） | AC-06-1～AC-06-3 | D04已补拾得者主动查回执，通知不构成查询前提；参与者分工表达已补齐，UC不改号。 | E-04、E-05、E-06、E-11、E-17、E-14 | S01 T1（接收事实，回执为派生查询） | D04 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D04工作人员register与拾得者getReceipt分开；E-14仅通知候选启用后适用 |
| FR-07 | 登记与编号暂存物品 | US-07 | UC-07 | P0 | 候选；待确认（TBC-07） | AC-07-1～AC-07-3 | D04有编号冲突重试不多登记，≤3次及耗尽后仍写事件的缺口待审；原AC-07-2不放宽。 | E-04、E-05、E-06、E-11、E-17 | S01 T1 | D04、D05 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。编号唯一/receivedAt必填见C56；D04冲突重试，D05现场登记；重试耗尽未画 |
| FR-08 | 按编号和类别查找库存 | US-08 | UC-08 | P1 | 候选；草稿 | AC-08-1～AC-08-2 | 保留既有证据及TBC；范围待评审 | E-02、E-05、E-06 | S01 当前库存状态（只读筛选，非独立转换） | D05 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D05按本暂存点查询库存及403，不把只读查询算新增状态迁移 |
| FR-09 | 了解归属证明方式 | US-09 | UC-09 | P0 | 候选；待确认（TBC-07） | AC-09-1～AC-09-2 | 保留既有证据及TBC；范围待评审 | E-08 | 不适用：证明指引不改变申请/物品状态 | D06 | C56未合并；Q58未合并；非批准/非实现证据。D06首段查看证明类型及隐私指引，E-08关联证明类型，未建独立指引界面类 |
| FR-10 | 审核归属证据 | US-10 | UC-10 | P0 | 候选；待确认（TBC-02） | AC-10-1～AC-10-4 | Q58 D06/D10先审计后返回表达已一致；UC仍缺访问审计；类图证明/审核依赖申请，现场无申请关联及非通过审核留痕仍有缺口。 | E-02、E-06、E-07、E-08、E-09、E-17 | S02 C2/C5/C6 | D06、D10 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D06自审拒绝/三结论；D10支撑材料审计约束；现场无申请及非通过审核记录仍有缺口 |
| FR-11 | 确认交付并阻止重复领取 | US-11 | UC-11 | P0 | 候选；草稿 | AC-11-1～AC-11-4 | S54 T4已修正整体守卫；Q58 D07补409和交付通知；无阻塞申请集合、现场通知claimId、原子性表达仍待审。 | E-06、E-07、E-10、E-11、E-12、E-17、E-14 | S01 T4/T7 | D07 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。Handover关联可空申请；D07唯一约束409和notifyDelivered；其他阻塞集合/无申请通知参数待定 |
| FR-12 | 保护敏感信息及核验材料（非功能） | US-12 | UC-12 | P0 | 候选；草稿 | AC-12-1～AC-12-4 | 非功能型；对应字段最小披露与材料安全 | E-02、E-04、E-08、E-17 | 不适用：隐私是跨状态约束，无独立隐私状态图 | D02、D10 | C56未合并；Q58未合并；非批准/非实现证据。D02仅公开字段约束，D10为主覆盖；不等于加密/删除/全部安全措施已建模 |
| FR-13 | 关键节点通知 | US-13 | UC-13 | P2 | 候选；待验证（TBC-04） | AC-13-1～AC-13-2 | P2不变；Q58交付/裁定通知已有动作支持；C56分渠道记录与D11同一NT更新冲突、未授权重试和多渠道范围仍待TBC-04/12。 | E-07、E-14 | S02 C1～C6通知动作；S01 T4通知动作（不是Notification状态机） | D04、D07、D08、D11、D13 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D11主通知场景，其余为实际触发点；D06未画通知消息；C56与D11记录身份冲突 |
| FR-14 | 多人认领争议复核 | US-14 | UC-14 | P2 | 候选；待确认（TBC-02） | AC-14-1～AC-14-2 | P2；S01/争议表已有维持分支，D08补已裁定/经手/通知却未画维持和AuditLog；终态申请裁定与撤回解争议仍待审。 | E-06、E-07、E-11、E-12、E-14、E-17 | S01 T2/T3/T3b；ClaimDispute D1～D4 | D08 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D08裁定后争议已裁定/经手/通知；E-17审计由需求及S01约束支撑，D08未画AuditLog |
| FR-15 | 长期无人认领物品处置留痕 | US-15 | UC-15 | P2 | 候选；待确认（TBC-03） | AC-15-1～AC-15-4 | P2；审批即记录处置原语义保留，D09已画异人审批；T6延长仅S01支持；执行确认仍建议，审计/延长分支未画。 | E-06、E-07、E-12、E-13、E-17 | S01 T5/T6/T8 | D09 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D09明确审批人与发起人不同；T6延长仅S01有，D09未画；图缺审计，不删除需求 |
| FR-16 | 更新寻物信息及处理状态 | US-16 | UC-16 | P0 | 候选；草稿·TBC-08 | AC-16-1～AC-16-3 | D13已下架只读，但仅UI分支；LostItemPost L1～L4追溯错号登记，二次确认/重开仍TBC-08。 | E-01、E-03 | LostItemPost L2/L3/L4（原表错标FR-05，见§4.2） | D13 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。本人维护/已下架只读；L4误标更正语义可关联，二次确认仍TBC-08 |
| FR-17 | 向失主反馈物品线索 | US-17 | UC-17 | P1 | 候选；待确认（TBC-04） | AC-17-1～AC-17-2 | D13补敏感串UI拦截；原隐私要求保留，服务端校验未画，不编造已完成。 | E-03、E-15、E-14 | LostItemPost当前寻找状态约束（线索本身不触发状态转换） | D13 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D13敏感线索拦截及仅寻找中受理；E-14通知条件适用；服务端检查未画 |
| FR-18 | 提交在线认领申请 | US-18 | UC-18 | P2 | 候选；待验证（TBC-06） | AC-18-1～AC-18-3 | P2默认关闭；applicationNo唯一有C56支持；多份关联不是并行策略批准，终态重申规则仍TBC-06/TBD-04。 | E-01、E-06、E-07、E-08 | S02 C1；S01/S02 §3.6终态受理限制 | D06 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。applicationNo唯一见C56；D06开关/创建申请；并行策略与终态重申仍TBC-06/TBD-04 |
| FR-19 | 按审核要求补充归属证明 | US-19 | UC-19 | P2 | 候选；待验证（TBC-06） | AC-19-1～AC-19-3 | P2；S54具体7自然日/24:00/提醒为提案，正文获批配置与C3表守卫不一致；原AC-19-3未批不自动失效边界保留。 | E-07、E-08、E-09 | S02 C2/C3/C4 | D06 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。补证追加回待审核；自动失效在S02，D06只有文字未画超期分支；7自然日仍待批准配置 |
| FR-20 | 查看本人认领申请进度 | US-20 | UC-20 | P2 | 候选；待验证（TBC-06） | AC-20-1～AC-20-2 | P2；S02终态与D08裁定改申请冲突，D06只查申请、未读取交付事实；原领取/冻结语义保留待审。 | E-06、E-07、E-10 | S02审核枚举与S01交付结果派生（两对象关联，非新增申请状态） | D06 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D06仅本人查询；交付事实由类关联支持，D06未读取HandoverRecord；终态/裁定冲突待审 |
| FR-21 | 查询物品接收和经手记录 | US-21 | UC-21 | P1 | 候选；待确认（TBC-02） | AC-21-1～AC-21-4 | D05已有时间线查询/查看审计；D08经手补齐，D08/D09关键AuditLog仍缺图，不删除原9类审计要求。 | E-06、E-11、E-17 | S01 T1/T4/T5留痕；ClaimDispute D4追加说明 | D04、D05、D07、D08 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D05时间线主覆盖，其余为事件来源；D08仅经手、D09审计缺口见§4.2 |
| FR-22 | 处理虚假或不合规的公开信息 | US-22 | UC-22 | P1 | 候选；待确认（TBC-02） | AC-22-1～AC-22-3 | S03已按下架前状态恢复，D12补不可举报/恢复；previousStatus数据载体、寻物治理及巡查无举报单仍缺口；不改举报范围。 | E-03、E-04、E-16、E-17 | S03 P2～P5；LostItemPost L5/L6 | D12 | C56未合并；S54已合并；Q58未合并；非批准/非实现证据。D12下架/不可举报/恢复；仅FoundItemPost生命线，巡查无举报单及previousStatus字段缺口待审 |
| FR-23 | 角色权限隔离（非功能） | US-23 | UC-23 | P0 | 候选；草稿·TBC-02 | AC-23-1～AC-23-6 | 非功能型；同时测允许与禁止项 | E-01、E-02、E-17 | 不适用：暂无Role/权限状态机，权限作为跨图守卫 | D04、D05、D06、D08、D10、D12 | C56未合并；Q58未合并；非批准/非实现证据。D10主鉴权与403，其余具体操作检查；角色分配/撤销及认证未完整建模 |
| FR-24 | 公开信息检索响应与易用性（非功能） | US-24 | UC-24 | P0 | 候选；草稿·TBC-05 | AC-24-1～AC-24-4 | 非功能型；SRS暂保留P0，US为P1，待评审统一；顺序图不适用 | 不适用：无性能/易用性分析类，见验证矩阵 | 不适用：性能/易用性无独立业务状态机 | 不适用：UC-24由性能/易用性验证覆盖 | 非批准/非实现证据。源Q58 §3.1明确UC-24无顺序图；类图不表达响应时间/易用指标，使用SRS§9.2及本矩阵§3验证方式 |
| FR-25 | 接入经授权的外部通知渠道 | US-25 | UC-25 | P2 | 候选；待选型（TBC-04） | AC-25-1～AC-25-2 | P2真实授权/同意/接入边界保留；逐渠道记录身份及未授权重试有冲突；不能把固定微信短信邮件loop当三渠道全必做。 | E-14 | 不适用：没有Notification投递状态图；S02只是业务事件来源 | D11 | C56未合并；Q58未合并；非批准/非实现证据。D11外部发送/回执/失败；C56单渠道记录与D11同一NT更新冲突，授权前置和多渠道范围待审 |

## 3. 非功能需求及验证方式

所有工程数值均拟议，环境/指标由SRS §5、§9.2与TBC-05/10/12确定。以下为已有条目的验证关联，不是新增需求或已通过测试。

| NFR ID | 归属/相关 FR | 已有 US / UC | 验证方法与判据 | 状态 | 类图元素 | 状态图元素 | 顺序图元素 | 模型依据及未覆盖边界 |
|---|---|---|---|---|---|---|---|---|
| NFR-PERF-01 | FR-24（检索场景FR-02） | US-24 / UC-24 | 记录环境；1000条合成公开数据、100次组合检索；≥95次≤3秒，结果符合条件，无5xx | 拟议阈值，待审 | E-04 | 不适用：无性能状态机 | D02 | C56未合并；Q58未合并；E-04/D02仅提供检索测量场景，不表达P95/容量；阈值仍由原验证方法检验；验证结果未执行。 |
| NFR-PERF-02 | FR-24 | US-24 / UC-24 | 3页、每页10次，记录设备/校园网及移动网；P75 FCP≤2秒、TTI≤2.5秒 | 拟议，待审 | 不适用：质量/过程指标无独立实体模型 | 不适用：页面加载指标无业务状态机 | D01、D02、D03 | Q58未合并；三条页面路径仅作测量对象；无性能分析模型，FCP/TTI须另测；验证结果未执行。 |
| NFR-SEC-01 | FR-12 | US-12 / UC-12 | 公开列表/详情/检索逐字段白名单检查，非公开字段泄露为0；授权者只见范围内字段 | 权限细则待确认 | E-02、E-04、E-08 | 不适用：字段隔离为跨状态约束 | D02、D03、D10 | C56未合并；Q58未合并；公开白名单/私有证据有场景支持，不代表全部字段及授权实现完成；验证结果未执行。 |
| NFR-SEC-02 | FR-12 | US-12 / UC-12 | 检查口令哈希、敏感字段存储、私有材料、日志脱敏及密钥；下载过期/越权访问失败 | 5分钟拟议；待审 | E-01、E-08、E-17 | 不适用：未建存储安全状态机 | D10 | C56未合并；Q58未合并；D10私有材料引用/短时链接/先审计；口令哈希、加密、密钥管理未被模型充分表达；验证结果未执行。 |
| NFR-SEC-03 | FR-23 | US-23 / UC-23 | 访客+三类角色×14功能域，纵向及水平越权全拒；正向授权成功，响应无越权字段 | 矩阵待确认 | E-01、E-02 | 不适用：Role是权限集合，无独立状态图 | D04、D05、D06、D08、D10、D12 | C56未合并；Q58未合并；操作鉴权/拒绝分支部分覆盖；角色变更、全矩阵与水平越权仍须原方法验证；验证结果未执行。 |
| NFR-SEC-04 | FR-21（相关FR-10/23） | US-21 / UC-21；相关UC-10/23 | 核对9类已启用关键操作日志，字段完整率100%，材料访问逐次留痕；先记审计后返回/失败拒返已有Q58 D06/D10支持，仍待PR评审与实际验证；拒绝改删历史 | 未启用候选操作列不适用 | E-11、E-17 | S01 T1/T4/T5审计动作 | D04、D05、D06、D07、D10、D12 | C56未合并；S54已合并；Q58未合并；访问前审计在Q58支持；D08缺AuditLog、D09缺经手/审计明示；9类覆盖不宣称闭环；验证结果未执行。 |
| NFR-PRIV-01 | FR-12 | US-12 / UC-12 | 每收集字段有用途，无禁止号码/口令，说明与删除申请入口可用；响应期限另行评审 | 7工作日仅拟议 | E-01、E-04、E-08、E-15 | 不适用：未建个人信息删除状态图 | D01、D03、D10、D13 | C56未合并；Q58未合并；最小字段/敏感串/私有材料部分覆盖，删除入口/时限/日志脱敏仍需验证；D13只有UI拦截；验证结果未执行。 |
| NFR-USE-01 | FR-24 | US-24 / UC-24 | 5名首次使用者任务走查；≥4人5分钟完成发布，3步到检索且≥4人区分接收状态 | 拟议，待审 | 不适用：质量/过程指标无独立实体模型 | 不适用：任务用时/步数不是实体状态 | D01、D02、D03 | Q58未合并；不适用类图维度：无易用性分析类；顺序图仅任务路径，不证明5分钟/3步指标；验证结果未执行。 |
| NFR-REL-01 | FR-11（相关FR-06/10） | US-11 / UC-11；相关UC-06/10 | 2～10并发与重复请求、事务故障注入；仅一次有效交付，状态/交付/经手/审计一致 | 规模拟议；待执行 | E-06、E-10、E-11、E-17 | S01 T4/T7 | D07 | C56未合并；S54已合并；Q58未合并；唯一交付/409有模型依据；事务原子性、回滚和故障注入仍须验证，不编造已通过结果；验证结果未执行。 |
| NFR-MAINT-01 | 无独立业务FR；CON-01/02/03 | 不适用：课程/过程约束，无独立US/UC | CI、静态检查、覆盖率报告与合并记录；核心覆盖率60%拟议；本次未查分支保护设置 | 待原课程材料/后续工程验证 | 不适用：质量/过程指标无独立实体模型 | 不适用：CI/覆盖率/过程约束无业务状态机 | 不适用：课程/CI过程约束，无业务交互图 | 类图/顺序图均不适用：无CI或维护性模型；保留原过程验证方法，无独立US/UC；验证结果未执行。 |
| NFR-COMP-01 | FR-24 | US-24 / UC-24 | 5类浏览器/设备走查发布、检索、详情、本人管理；记录版本/375px截图与遮挡问题 | 目标环境拟议 | 不适用：质量/过程指标无独立实体模型 | 不适用：浏览器兼容性无业务状态机 | D01、D02、D03、D13 | Q58未合并；不适用类图维度：无兼容分析模型；图仅供选择跨端走查路径，需真实设备验证；验证结果未执行。 |
| NFR-INT-01 | FR-25 | US-25 / UC-25 | 获批启用后做401/超时/限流故障注入；失败可查、不改变审核结论、不泄密；10秒/3次重试拟议 | 随P2方案待选型 | E-14 | 不适用：Notification状态字段非独立状态机 | D11 | C56未合并；Q58未合并；逐渠道结果/回执部分支持；未授权重试、固定渠道loop及记录身份冲突待审；保留故障注入判据；验证结果未执行。 |

## 4. 编号及内容冲突登记

### 4.1 历史同号异义（仅供识别旧引用，不批量重编号）

历史提交a168f3d的SRS附录A与现行用例同号但含义不同。随后b5c18c5已完成对齐，CHG-002明确该事实。本表列出历史编号与当前编号的含义差异，**不是建议把当前编号退回旧编号**。推荐统一引用main中use-cases.md的UC-01～25；旧稿仍按原提交保留，后续需定位“业务”后再逐项迁移旧引用，不能机械同号替换。

| 冲突编号 | 历史 a168f3d 含义 | main 当前有效含义 |
|---|---|---|
| UC-01 | 登录并绑定校园身份 | 发布寻物信息 |
| UC-02 | 分配与撤销角色 | 分类检索招领信息 |
| UC-03 | 维护暂存点与服务时段 | 查询暂存状态及领取指引 |
| UC-04 | 发布寻物信息 | 发布拾物信息 |
| UC-05 | 修改寻物信息并标记找回 | 查询物品移交渠道 |
| UC-06 | 发布招领信息 | 查看移交接收结果 |
| UC-07 | 检索并筛选公开信息 | 登记与编号暂存物品 |
| UC-08 | 查看详情、接收状态与领取指引 | 按编号和类别查找库存 |
| UC-09 | 提交物品线索 | 了解归属证明方式 |
| UC-10 | 查看归属证明指引 | 审核归属证据 |
| UC-11 | 登记暂存物品并生成编号 | 确认交付并阻止重复领取 |
| UC-12 | 按编号/类别查询库存 | 保护敏感信息及核验材料（非功能） |
| UC-13 | 确认接收并生成回执 | 关键节点通知 |
| UC-14 | 查询物品经手记录 | 多人认领争议复核 |
| UC-15 | 提交在线认领申请 | 长期无人认领物品处置留痕 |
| UC-16 | 补交归属证明 | 更新寻物信息及处理状态 |
| UC-17 | 审核归属证据 | 向失主反馈物品线索 |
| UC-18 | 查询本人认领进度 | 提交在线认领申请 |
| UC-19 | 确认交付并防重复领取 | 按审核要求补充归属证明 |
| UC-20 | 发起并裁定认领争议 | 查看本人认领申请进度 |
| UC-21 | 审批逾期物品处置 | 查询物品接收和经手记录 |
| UC-22 | 接收站内通知 | 处理虚假或不合规的公开信息 |
| UC-23 | 通过外部渠道发送通知 | 角色权限隔离（非功能） |
| UC-24 | 举报不实或违规信息 | 公开信息检索响应与易用性（非功能） |
| UC-25 | 下架并记录处理理由 | 接入经授权的外部通知渠道 |

历史另含UC-NF-01（角色权限隔离与越权拒绝）/UC-NF-02（公开检索性能），现行使用UC-12/23/24三个非功能用例；不将旧编号继续填入现行映射。现行25个UC定义无重号、无同号异义。

### 4.2 现行内容待协商项

| 条目 | 不一致或缺口 | 本稿建议/边界 | 状态 |
|---|---|---|---|
| UC-06 / FR-06；顺序图F-02 | 先前工作人员写入与拾得者查询混用；Q58 D04现已加入主动getReceipt路径 | 原US/UC参与者不变，回执查询不依赖通知；通知是否纳入仍TBC-04 | 表达缺口已在PR #58 head补齐，未合并 |
| UC-10 / FR-10；D06/D07/D10、类图E8/E9 | Q58 D06/D10现均先审计后返回，旧顺序差异解除；UC缺访问审计、C56证明/审核仍必须关联申请，D07现场交付可无申请 | 保留原审核/现场路径；现场材料/结论保存方式及UC访问步骤待评审；不得仅据模型删需求 | 顺序表达已补（PR未合并）；关联缺口保留 |
| UC-11 / FR-11；S01 T4/D07 | S54 T4已修正现场或分支整体守卫；Q58 D07仍只显式核对申请通过/现场和争议，未画其他阻塞集合；无申请却notifyDelivered(claimId) | 相同部分是现场/线上同守卫、无争议、一次交付与409；具体阻塞集合、现场通知收件人/参数待定 | 整体守卫旧歧义解除；细化仍待TBC-06/04 |
| FR-14 / UC-14备选4a | 原UC撤回自动解除与SRS、S54 ClaimDispute须复核裁定不一致 | 保留原管理员复核与争议锁；维持仍待复核，撤回是否自动解锁待模型TBD-05/TBC-02 | 保留冲突，未擅改UC |
| FR-19 / UC-19；S02 C3/C4/D06 | S54正文只在批准配置后失效，但C3/C4图表含固定7自然日；24:00扫描和精确7天边界不明；次数未定，D06未画失效 | 保留AC-19-3未批不自动失效/拒收；7天算法、提前1天提醒、幂等失效仅记录提案，需统一守卫与计时 | 待TBC-06/04/12及TBD-02/04 |
| FR-24 / US-24 | SRS P0，用户故事P1；UML不表达性能/易用性阈值 | 保留原优先级分歧；模型不适用写原因，原NFR验证方法保留，不虚构模型ID/测试通过 | 待TBC-05/12 |
| §7.3 / UC-04/11/20；S01/S02/S03、D07/D08 | 原SRS 2.0含待接收/申请冻结/已领取，S54采用分对象；Q58 §0.3仍列CustodyRecord待接收、D02仍返回待核实，均不在S01枚举 | 保留原业务语义及候选归属，不新造待核实保管枚举；登记显示/实体状态、终态指引和旧状态差异待同步 | S01或条件已修；枚举/展示差异保留 |
| FR-15/22 / UC-15/22 | 永久保留与拟议期限/删除冲突仍在；处置审批后入终态仍一致；独立执行确认未成为已有图步骤 | 保留不可覆盖历史及TBC-10；AC-15-4独立执行确认仍建议；T6延长由S01定义，D09未画，不假称全覆盖 | 原议题保留；D09延长/审计缺口另列 |
| FR-04 / UC-04 | S54 S03 P1与Q58 D03仍为校验后发布，UC-04预审策略未决；D03未展示全部公开前隐私服务端校验 | 保持原隐私要求和TBC-11，不把创建/发布分离或预审提升为既定新增流程 | 待范围评审，图覆盖不等于已批准 |
| FR-22 / US-22 / UC-22；类图/S03/D12 | Q58 D12补已下架不可举报及恢复；S54恢复previousStatus；C56未列previousStatus/等效历史，D12仅FoundItemPost，巡查仍依赖reportId | 恢复旧固定已发布问题已解除；补数据依据与LostItemPost治理覆盖、无举报单结构待审；不改变本期举报候选范围 | 部分解除；数据和范围缺口保留 |
| FR-13/25；D04/D07/D11/D13、类图Notification | C56按eventId/recipient/channel分记录；Q58 D11仍一个NT create后逐渠道update。D07已改notifyDelivered，旧已交付/可领取歧义解除 | 不擅改模型：PR评审统一记录身份与幂等键/站内阅读状态；P2/事件集/开关/外发条件继续待确认 | 交付事件表达已补（PR未合并）；记录冲突保留 |
| 顺序图F-01/05/06/08 | 当前main/C56已含FR-02、登记unique、现场关联0..1；C56进一步receivedAt必填/applicationNo唯一。Q58部分历史F清单未反映新head | 按本轮固定源码检查，不重复当成全部未修，也不把已修属性等同需求批准；F-05记录身份仍真实存在 | 属性/命名已有源码支持；保留历史登记 |
| Notification授权/范围；FR-13/25、Q58 D11 | D11把未授权与超时/鉴权失败合并重试，固定微信→短信→邮件loop；SRS要求事前授权/同意及至少一种合法集成，S54通知动作受P2边界 | 不得未经同意发出或重试，不强制实现全部渠道；建议在PR评审明确可用已授权渠道、记录ID和失败分类，保留原SRS | 待TBC-04/12，PR未合并 |
| ClaimReview/OwnershipEvidence/AuditLog；FR-10 | C56审核/证据每条关联1份申请；S54 C2/C5/C6均创建ClaimReview，Q58 D06仅通过分支create Review，需补充/不通过只改申请 | 保留三类决定的理由、人员、时间留痕；现场关联和非通过记录如何保存交负责人评审，不删原审核要求 | 仍有结构/行为覆盖缺口 |
| ClaimDispute/CustodyEvent/审计；FR-14/21 | Q58 D08已补已裁定、CustodyEvent、notifyResolved，但无维持分支或AuditLog；S54 §3.6把通过/不通过列终态，D08可改申请。S01 T3最终裁定入库，争议表D2又可据结论维持冻结 | 区分争议期间不改与裁定后能否改；区分S01 T3b/争议D3待复核维持和D2裁定后维持，保留原恢复/冻结语义交评审；原审计要求不删 | 部分补齐；终态/维持/审计冲突保留 |
| D04重试与D09延长/留痕；FR-07/15/21 | D04 loop≤3次无成功break/耗尽拒绝分支，循环后仍写事件/通知；AC-07-2原为不因冲突失败。D09无T6延长及CustodyEvent/AuditLog消息，S01 T5要求审计 | 次数仅提案，不把失败当成功；保留原并发/真实事件/留痕要求，延长和审计作为模型缺口而非删需求 | 待实现策略/PR评审，未执行软件测试 |
| LostItemPost表追溯号；FR-01/05/16 | S54 §3.4 L1～L4实为发布寻物/找回/关闭/更正，却标FR-05/UC-05（当前是查询移交渠道）；L4未写原SRS二次确认，已关闭重开未画 | 按语义将L1暂关联FR-01、L2～L4关联FR-16并明确错号，不改任何US/UC；由状态图负责人核正源表，TBC-08重开继续待定 | 模型实际编号错误，禁止机械同号映射 |
| 状态图验收引用；AC-10/13/15/19/22 | S54 G-01～04仍建议已存在AC；C2用AC-10-1（实际不通过），P5用AC-22-2（实际重复举报），T3b引用G-04（实际通知），P3核查归UC-04混淆治理 | 保留78个AC不复用改号；矩阵使用本SRS真实含义，源表引用需负责人评审纠正，不能宣称模型验收追溯全闭环 | 编号/语义冲突保留 |
| D13隐私/只读服务端闭环；FR-16/17 | D13下架只读与敏感线索拒绝原样提交只画UI分支，未画服务端同等校验；原SRS有服务端权限和隐私要求 | 补SRS说明既有要求并保留模型缺口；不把页面拦截当实现/安全验收通过 | 表达部分补齐（PR未合并），端到端未证实 |
| 实体属性/关联未充分支撑原需求；§7.1 | C56未列若干原SRS属性，如更新/发布人、保管地点字段、争议时间、通知模板/重试、日志来源；StorageLocation关联0..1和AuditLog.actor可空需限定语境 | 保留需求属性与必填/责任留痕，新增模型列供逐项对照；由负责人确认等效关联或补字段，不能因图未画而删原需求 | 模型设计缺口待评审，不自动提升新增属性 |

## 5. 模型覆盖与来源索引

本节落实原“后续扩展”约定；与第2/3节是同一明细入口的正向和反向索引，不是第二份冲突矩阵。映射按类/属性/关联、状态表/守卫、顺序消息逐项核对；C56与Q58未合并，第二阶段提交前必须重新核实head及合并状态。没有真实测试ID或结果。

| 模型名称 | 文件/固定版本位置 | 实际模型元素ID | 对应FR/NFR（含条件性/相关场景） | 来源状态 | 对应依据 | 尚未解决的问题 |
|---|---|---|---|---|---|---|
| 类图 / 用户账户 UserAccount | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-01（drawio cell C1） | FR-01、FR-04、FR-16、FR-18、FR-23、NFR-SEC-02、NFR-SEC-03、NFR-PRIV-01 | C56：PR #56未合并 | 属性见源cell C1-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | 角色集合由与Role的关联承载；姓名/身份最小字段仍TBC-01，未要求新增个人信息。 |
| 类图 / 角色与权限 Role | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-02（drawio cell C2） | FR-02、FR-03、FR-08、FR-10、FR-12、FR-23、NFR-SEC-01、NFR-SEC-03 | C56：PR #56未合并 | 属性见源cell C2-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | 属性name及permissions与授权概念对应；实际角色权限仍TBC-02。 |
| 类图 / 寻物信息 LostItemPost | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-03（drawio cell C3） | FR-01、FR-16、FR-17、FR-22 | C56：PR #56未合并 | 属性见源cell C3-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | 模型未列发布人/更新时间字段；寻物进度不等于实物状态，previousStatus或等效历史载体待补。 |
| 类图 / 招领信息 FoundItemPost | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-04（drawio cell C4） | FR-02、FR-03、FR-04、FR-06、FR-07、FR-12、FR-22、NFR-PERF-01、NFR-SEC-01、NFR-PRIV-01 | C56：PR #56未合并 | 属性见源cell C4-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | public/private字段一致；S03恢复需previousStatus或等效历史，当前类图未列，不能假装已有。 |
| 类图 / 暂存点 StorageLocation | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-05（drawio cell C5） | FR-03、FR-05、FR-06、FR-07、FR-08 | C56：PR #56未合并 | 属性见源cell C5-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | 联系人为原SRS要求、模型未列；核实状态类型为StorageVerificationStatus。 |
| 类图 / 暂存登记 CustodyRecord | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-06（drawio cell C6） | FR-03、FR-06、FR-07、FR-08、FR-10、FR-11、FR-14、FR-15、FR-18、FR-20、FR-21、NFR-REL-01 | C56：PR #56未合并 | 属性见源cell C6-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | receivedAt: DateTime [1]；registrationNo全局唯一。FoundItemPost端0..1、ClaimApplication端0..*、HandoverRecord端0..1。StorageLocation端0..1不等于取消保管地点必填。 |
| 类图 / 认领申请 ClaimApplication | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-07（drawio cell C7） | FR-10、FR-11、FR-13、FR-14、FR-15、FR-18、FR-19、FR-20 | C56：PR #56未合并 | 属性见源cell C7-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | applicationNo全局唯一；每份申请关联1个CustodyRecord，一物0..*申请。归属描述保留为SRS要求，模型可由Evidence承载但未裁定；同用户同物进行中唯一仍BR-18-1/TBC-06。 |
| 类图 / 归属证据 OwnershipEvidence | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-08（drawio cell C8） | FR-09、FR-10、FR-12、FR-18、FR-19、NFR-SEC-01、NFR-SEC-02、NFR-PRIV-01 | C56：PR #56未合并 | 属性见源cell C8-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | description/fileRef均可选，按证据类型填写；仍必须关联1份申请，现场无申请核验关联缺口保留。 |
| 类图 / 审核记录 ClaimReview | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-09（drawio cell C9） | FR-10、FR-19 | C56：PR #56未合并 | 属性见源cell C9-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | 模型对申请关联为1；无申请现场核验结构待定。需补充/不通过的ClaimReview创建在D06未画，不删审核决定留痕要求。 |
| 类图 / 交付记录 HandoverRecord | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-10（drawio cell C10） | FR-11、FR-20、NFR-REL-01 | C56：PR #56未合并 | 属性见源cell C10-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | 对CustodyRecord为1，物品端交付0..1；对ClaimApplication双端0..1，允许现场无申请。唯一有效交付与具体守卫分开确认。 |
| 类图 / 经手记录 CustodyEvent | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-11（drawio cell C11） | FR-06、FR-07、FR-11、FR-14、FR-21、NFR-SEC-04、NFR-REL-01 | C56：PR #56未合并 | 属性见源cell C11-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | type/handledBy/occurredAt/result支撑只追加经手记录；原备注字段模型未列，不删原SRS要求。 |
| 类图 / 认领争议 ClaimDispute | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-12（drawio cell C12） | FR-11、FR-14、FR-15 | C56：PR #56未合并 | 属性见源cell C12-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | resolvedBy/resolution可选表示待裁定阶段；待复核/已裁定及维持分支见main §3.5；时间字段原SRS保留但模型未列。 |
| 类图 / 逾期处置记录 ItemDispositionRecord | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-13（drawio cell C13） | FR-15 | C56：PR #56未合并 | 属性见源cell C13-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | approver/method/processedAt可空对应申请尚未完成；独立执行确认字段仍为待审扩展，审批人与发起人不得相同。 |
| 类图 / 通知 Notification | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-14（drawio cell C14） | FR-06、FR-11、FR-13、FR-14、FR-17、FR-25、NFR-INT-01 | C56：PR #56未合并 | 属性见源cell C14-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | 按eventId/recipient/channel分别建记录；receiptId及readAt可空，站内阅读与外部受理区别见PR #56约定。原模板/重试/地址字段保留；D11同一NT更新冲突仍待评审。 |
| 类图 / 物品线索 ItemTip | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-15（drawio cell C15） | FR-17、NFR-PRIV-01 | C56：PR #56未合并 | 属性见源cell C15-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | 关联1份LostItemPost；仅发布者/授权者可见；敏感信息拒绝原样提交，图未充分表达服务端校验。 |
| 类图 / 举报与处置记录 ContentReport | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-16（drawio cell C16） | FR-22 | C56：PR #56未合并 | 属性见源cell C16-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | reporter必填、resolution/resolvedAt可选；巡查无举报单/举报人可空及寻物治理全路径仍未统一。 |
| 类图 / 审计日志 AuditLog | [models/class-diagram.drawio](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/models/class-diagram.drawio)；[约定](https://github.com/wwwchangjin/campus-lost-found-system/blob/f711b0e4460f22a26d6be946f1e4ab8592d844c2/docs/uml-modeling-conventions.md) | E-17（drawio cell C17） | FR-01、FR-06、FR-07、FR-10、FR-11、FR-12、FR-14、FR-15、FR-21、FR-22、FR-23、NFR-SEC-02、NFR-SEC-04、NFR-REL-01 | C56：PR #56未合并 | 属性见源cell C17-attrs；关联见图边端点；SRS§7.1保留原需求并增加模型列 | actor为[0..1]；原SRS关键授权操作须有操作者，哪些匿名事件允许为空待TBC-02；原来源IP等模型未列，9类审计要求不删。 |
| 状态 / S01 | [models/state-diagrams/S01-custody-record.mmd](https://github.com/wwwchangjin/campus-lost-found-system/blob/28ce790cb8e0c7a9919e1c1fb4717cd6d82fff8f/models/state-diagrams/S01-custody-record.mmd) | T1～T8及T3b | FR-03、FR-06、FR-07、FR-08、FR-11、FR-13、FR-14、FR-15、FR-18、FR-20、FR-21 | S54：PR #54已合并main | §3.1实际表/源；创建即入库/统一T4/维持与终态 | 具体未决见§4.2；非需求批准证据 |
| 状态 / S02 | [models/state-diagrams/S02-claim-application.mmd](https://github.com/wwwchangjin/campus-lost-found-system/blob/28ce790cb8e0c7a9919e1c1fb4717cd6d82fff8f/models/state-diagrams/S02-claim-application.mmd) | C1～C6 | FR-10、FR-13、FR-18、FR-19、FR-20、FR-25 | S54：PR #54已合并main | §3.2实际表/源；审核/补证/失效及通知 | 具体未决见§4.2；非需求批准证据 |
| 状态 / S03 | [models/state-diagrams/S03-found-item-visibility.mmd](https://github.com/wwwchangjin/campus-lost-found-system/blob/28ce790cb8e0c7a9919e1c1fb4717cd6d82fff8f/models/state-diagrams/S03-found-item-visibility.mmd) | P1～P5 | FR-04、FR-22 | S54：PR #54已合并main | §3.3实际表/源；公开校验、核查、按previousStatus恢复 | 具体未决见§4.2；非需求批准证据 |
| 状态 / LostItemPost | [models/state-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/28ce790cb8e0c7a9919e1c1fb4717cd6d82fff8f/models/state-diagrams.md) | L1～L6 | FR-01、FR-05、FR-16、FR-17、FR-22 | S54：PR #54已合并main | §3.4实际表/源；寻物进度/治理；L1～L4错标FR-05见§4.2 | 具体未决见§4.2；非需求批准证据 |
| 状态 / ClaimDispute | [models/state-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/28ce790cb8e0c7a9919e1c1fb4717cd6d82fff8f/models/state-diagrams.md) | D1～D4（表内局部号） | FR-14、FR-21 | S54：PR #54已合并main | §3.5实际表/源；争议创建、裁定、维持及追加说明 | 具体未决见§4.2；非需求批准证据 |
| 顺序 / D01 发布寻物信息 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L94) | D01 | FR-01 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D02 检索与查看暂存状态 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L129) | D02 | FR-02、FR-03、FR-12 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D03 发布拾物与查询移交渠道 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L177) | D03 | FR-04、FR-05 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D04 接收确认与移交回执 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L215) | D04 | FR-06、FR-07、FR-13、FR-21、FR-23 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D05 现场登记与库存查询 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L270) | D05 | FR-07、FR-08、FR-21、FR-23 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D06 认领申请、补证与审核 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L315) | D06 | FR-09、FR-10、FR-18、FR-19、FR-20、FR-23 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D07 交付确认与防重复领取 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L379) | D07 | FR-11、FR-13、FR-21 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D08 多人认领争议复核 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L432) | D08 | FR-13、FR-14、FR-21、FR-23 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D09 逾期物品处置 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L481) | D09 | FR-15 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D10 证据访问与字段过滤 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L531) | D10 | FR-10、FR-12、FR-23 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D11 通知与外部渠道 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L575) | D11 | FR-13、FR-25 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D12 举报与信息下架 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L612) | D12 | FR-22、FR-23 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |
| 顺序 / D13 寻物维护与线索反馈 | [models/sequence-diagrams.md](https://github.com/wwwchangjin/campus-lost-found-system/blob/64acff05db8b6a042bb3287553b397203a13bd98/models/sequence-diagrams.md#L664) | D13 | FR-13、FR-16、FR-17 | Q58：PR #58未合并 | 实际图题、生命线、消息及拒绝分支；约束性关联不冒充独立UC场景 | 实际覆盖/剩余缺口见上表备注及§4.2 |

**不适用与覆盖边界：** 24条FR有实际交互及实体关联；FR-24三个UML维度均不表达其质量指标，以SRS§9.2/本表§3验证方法覆盖，不能虚构图。12条NFR的原验证方法完整保留，11条可关联具体场景/数据对象但不代表阈值被模型证明；NFR-MAINT-01无业务模型，标不适用并保留过程验证。LostItemPost/ClaimDispute用真实转换表，不虚构S04/S05；图中实际编号错误明示而非迁就改需求。

## 6. 维护与检查

按[变更管理流程](change-management.md)，正式变更在同一PR中同步SRS、矩阵和修订记录；合并后复核main内容，验证后再关闭变更Issue。关联的25个用户故事Issue #19～43继续按其原有功能验收规则处理，不因草稿或文档合并自动关闭。

**2026-12-04局部修订说明：** 保留25行FR、12行NFR及既有US/UC映射，仅同步来源核对影响的含义、适用条件、AC条件和待审冲突。原[检查报告第10节](week11-requirements-review.md#10-2026-12-04-课堂评审前修订报告)作为先前检查记录保留；其中处置五阶段、通知机制、管理员核心/举报扩展及要求修图的建议，须结合本矩阵§4.2与SRS各条来源说明重新评审，不作为本次已确认结论。

**2026-12-11模型同步修订说明：** 第一阶段仅本地，未Commit/Push、未建Issue/PR、未改GitHub文件或关闭#19～#43。保留25组FR-US-UC及78个AC编号，原优先级/P2/TBC边界不变；追加17实体、3状态图和2补充转换表、13顺序图的实际关联，保留12条NFR验证方式及不适用说明；原§4.2议题全部重新核对，区分已补的表达与仍未解决冲突。PR #56/#58为未合并固定head；状态取PR #54已合并main。本稿等待用户审阅，批准后再重新核对模型更新并走第二阶段流程。
