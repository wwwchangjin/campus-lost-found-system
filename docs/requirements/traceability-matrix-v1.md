# 需求追溯矩阵 v1（已完成追溯复核）

维护人 王长今 · [复核记录](requirements-analysis-specification.md#6-评审记录) · 2026-12-16 · [任务 #62](https://github.com/wwwchangjin/campus-lost-found-system/issues/62)

沿用[历史矩阵 v0](https://github.com/wwwchangjin/campus-lost-found-system/blob/d9f81b6a4e2e83c3a829f2db7369855c7d1f9629/docs/traceability-matrix-v0.md)的同号映射，按 [SRS v3.0](srs-v3.0.md) §§3～5、9 和[故事](user-stories-v0.2.md)、[用例](use-cases.md)交叉核对。每行来源按列固定，见[设计输入](../design/design-input-v0.1.md)首表。E 对应 main 的[类图约定](../process/uml-modeling-conventions.md)，S、L、争议表对应 main 的[状态说明](../../models/state/README.md)，D 对应已合入 main 的 [#58](https://github.com/wwwchangjin/campus-lost-found-system/pull/58)（394b004），遗留分支单列在最后一栏。X 见[冲突表](../reviews/model-consistency.md)。斜线后的两位数字沿用前一 TBC 前缀。

[M1 实现与测试索引](#m1-coverage) · [联合验收记录](../testing/m1-acceptance.md) · [本人维护接口](../design/api-design.md#my-lost-posts)

## 1. 业务及非功能型故事

25 组同号关联，78 条 AC。P0 核心 12 项，P1 一般 6 项，P2 扩展 7 项。均待批准，前两档可供草图使用，P2 不排期。BR 列给出本条规则范围，跨项另受 CON-07、08、10 和 FR-12、23 约束。24 行有关联类和交互，仅表示场景覆盖。FR-24 保留 SRS P0 与 US-24 P1 差异。

| 需求 | 故事及用例 | 优先级及状态 | 角色及模块 | 设计用途与规则 | 类 E | 状态或约束 | 交互 D | 验收 | 覆盖边界及待决 |
|---|---|---|---|---|---|---|---|---|---|
| FR-01 发布寻物信息 | US-01 / UC-01 | P0 草稿 | 失主（R2） · 寻物 | 候选，BR-01-1～BR-01-3 | E-01、E-03、E-17 | LostItemPost L1（原表错标FR-05，按发布语义关联，见X17） | D01 | AC-01-1～AC-01-3 | 敏感命中未明确中止；TBC-04/12；X01、X17 |
| FR-02 分类检索招领信息 | US-02 / UC-02 | P0 草稿 | 访客、师生 · 检索 | 候选，BR-02-1～BR-02-3 | E-02、E-04 | 不适用：只读检索，不新增状态转换 | D02 | AC-02-1～AC-02-3 | 仅查询路径；TBC-12；X02 |
| FR-03 查询暂存状态及领取指引 | US-03 / UC-03 | P0 待确认（TBC-03） | 访客、失主 · 指引 | 候选，BR-03-1～BR-03-4 | E-04、E-05、E-06、E-02 | S01 当前保管状态（派生展示，非独立转换） | D02 | AC-03-1～AC-03-5 | 缺冻结和终态；TBC-03/12；X02 |
| FR-04 发布拾物信息 | US-04 / UC-04 | P0 草稿；发布审核策略待确认（TBC-11） | 拾得者（R2） · 招领 | 候选，BR-04-1～BR-04-4 | E-01、E-04 | S03 初始发布 / 待核实 | D03 校验失败、公开与暂不公开 | AC-04-1～AC-04-2 | M1-T01/T02/T03/T05 · #22、#106 · [发布规则与验证入口](../design/api-design.md#found-policy-m1)；文字按配置公开，带图暂不公开，敏感内容退回修改。人工预审与正式部署待定；TBC-11/12；X01、X03、X14 |
| FR-05 查询物品移交渠道 | US-05 / UC-05 | P1 待确认（TBC-03） | 拾得者、工作人员 · 暂存点 | 候选，BR-05-1～BR-05-4 | E-05 | 不适用：暂无StorageLocation状态机；LostItemPost L1～L4误标FR-05不得混入 | D03 | AC-05-1～AC-05-3 | D03 仅画查询，R3/R4 维护、仅 R4 核实待补图；TBC-03；X17 |
| FR-06 查看移交接收结果 | US-06 / UC-06 | P1 待验证（TBC-04） | 拾得者、工作人员 · 回执 | 候选，BR-06-1～BR-06-3 | E-04、E-05、E-06、E-11、E-17、E-14 | S01 T1（接收事实，回执为派生查询） | D04 | AC-06-1～AC-06-3 | 本人鉴权未画；TBC-04；X04 |
| FR-07 登记与编号暂存物品 | US-07 / UC-07 | P0 待确认（TBC-07） | 暂存点工作人员 · 登记 | 候选，BR-07-1～BR-07-3 | E-04、E-05、E-06、E-11、E-17 | S01 T1 | D04、D05 | AC-07-1～AC-07-3 | 耗尽退出缺失；TBC-07；X04、X13、X18 |
| FR-08 按编号和类别查找库存 | US-08 / UC-08 | P1 草稿 | 暂存点工作人员 · 库存 | 候选，BR-08-1～BR-08-3 | E-02、E-05、E-06 | S01 当前库存状态（只读筛选，非独立转换） | D05 | AC-08-1～AC-08-2 | 时间线授权另查；TBC-02；X05 |
| FR-09 了解归属证明方式 | US-09 / UC-09 | P0 待确认（TBC-07） | 访客、失主 · 证明 | 候选，BR-09-1～BR-09-3 | E-08（仅证明类型） | 不适用：证明指引不改变申请/物品状态 | D06 | AC-09-1～AC-09-2 | 仅证明指引；TBC-07；X06 |
| FR-10 审核归属证据 | US-10 / UC-10 | P0 待确认（TBC-02） | 暂存点工作人员 · 核验 | 候选，BR-10-1～BR-10-5 | E-02、E-06、E-07、E-08、E-09、E-17 | S02 C2/C5/C6 | D06、D10 | AC-10-1～AC-10-4 | 现场路径与非通过留痕不足；TBC-02/06/07/12；X06、X07 |
| FR-11 确认交付并阻止重复领取 | US-11 / UC-11 | P0 草稿 | 暂存点工作人员 · 交付 | 候选，BR-11-1～BR-11-4 | E-06、E-07、E-10、E-11、E-12、E-17、E-14 | S01 T4/T7 | D07 | AC-11-1～AC-11-4 | 缺提交前复核；TBC-06/09；X08 |
| FR-12 保护敏感信息及核验材料（非功能） | US-12 / UC-12 | P0 草稿 | 师生、工作人员 · 隐私 | 候选，BR-12-1～BR-12-4 | E-02、E-04、E-08、E-17 | 不适用：隐私是跨状态约束，无独立隐私状态图 | D02、D10 | AC-12-1～AC-12-4 | 仅白名单与访问示例；TBC-02/10/11；X07、X01 |
| FR-13 关键节点通知 | US-13 / UC-13 | P2 待验证（TBC-04） | 认领申请人、工作人员 · 通知 | 预留，BR-13-1～BR-13-3 | E-07、E-14 | S02 C1～C6通知动作；S01 T4通知动作（不是Notification状态机） | D04、D07、D08、D11、D13 | AC-13-1～AC-13-2 | 记录粒度冲突；TBC-04/12；X12 |
| FR-14 多人认领争议复核 | US-14 / UC-14 | P2 待确认（TBC-02） | 工作人员（发起）、管理员（裁定） · 争议 | 预留，BR-14-1～BR-14-3 | E-06、E-07、E-11、E-12、E-14、E-17 | S01 T2/T3/T3b；ClaimDispute D1～D4 | D08 | AC-14-1～AC-14-2 | 缺维持分支；TBC-02/06/12；X09 |
| FR-15 长期无人认领物品处置留痕 | US-15 / UC-15 | P2 待确认（TBC-03） | 工作人员（发起）、管理员（审批） · 处置 | 预留，BR-15-1～BR-15-4 | E-06、E-07、E-12、E-13、E-17 | S01 T5/T6/T8 | D09 | AC-15-1～AC-15-4 | 缺延长和审计；TBC-03/10；X10 |
| FR-16 更新寻物信息及处理状态 | US-16 / UC-16 | P0 草稿·TBC-08 | 失主 · 寻物 | 候选，BR-16-1～BR-16-3 | E-01、E-03 | LostItemPost L2/L3/L4（原表错标FR-05，见X17） | D13 | AC-16-1～AC-16-3 | 模型只读提示见 X14、X16、X17。M1 服务端校验属主、权限和版本，拒绝重开。操作 48 → 5 → 9，TBC-08/12 |
| FR-17 向失主反馈物品线索 | US-17 / UC-17 | P1 待确认（TBC-04） | 师生 · 线索 | 候选，BR-17-1～BR-17-3 | E-03、E-15、E-14 | LostItemPost当前寻找状态约束（线索本身不触发状态转换） | D13 | AC-17-1～AC-17-2 | 遮蔽仅界面；TBC-04/12；X16 |
| FR-18 提交在线认领申请 | US-18 / UC-18 | P2 待验证（TBC-06） | 失主 · 申请 | 预留，BR-18-1～BR-18-3 | E-01、E-06、E-07、E-08 | S02 C1；S01/S02 §3.6终态受理限制 | D06 | AC-18-1～AC-18-3 | 并行规则待定；TBC-06；X11 |
| FR-19 按审核要求补充归属证明 | US-19 / UC-19 | P2 待验证（TBC-06） | 认领申请人 · 补证 | 预留，BR-19-1～BR-19-3 | E-07、E-08、E-09 | S02 C2/C3/C4 | D06 | AC-19-1～AC-19-3 | 期限未批；TBC-06/12；X11 |
| FR-20 查看本人认领申请进度 | US-20 / UC-20 | P2 待验证（TBC-06） | 认领申请人 · 进度 | 预留，BR-20-1～BR-20-3 | E-06、E-07、E-10 | S02审核枚举与S01交付结果派生（两对象关联，非新增申请状态） | D06 | AC-20-1～AC-20-2 | 缺交付事实联查；TBC-02/06；X09、X11 |
| FR-21 查询物品接收和经手记录 | US-21 / UC-21 | P1 待确认（TBC-02） | 暂存点工作人员、管理员 · 经手 | 候选，BR-21-1～BR-21-4 | E-06、E-11、E-17 | S01 T1/T4/T5 对应事件；ClaimDispute D4追加说明 | D04、D05、D07、D08 | AC-21-1～AC-21-4 | 九类审计未全画；TBC-02/10；X05、X10 |
| FR-22 处理虚假或不合规的公开信息 | US-22 / UC-22 | P1 待确认（TBC-02/11）；举报候选 | 管理员（直接核查）；师生举报为候选 · 治理 | 候选，BR-22-1～BR-22-5 | E-03、E-04、E-16、E-17 | S03 P2～P5；LostItemPost L5/L6 | D12 | AC-22-1～AC-22-3 | 缺直接巡查；TBC-02/10/11；X03、X15 |
| FR-23 角色权限隔离（非功能） | US-23 / UC-23 | P0 草稿·TBC-02 | 师生、工作人员、管理员 · 授权 | 候选，BR-23-1～BR-23-5 | E-01、E-02、E-17 | 不适用：暂无Role/权限状态机，权限作为跨图守卫 | D04、D05、D06、D08、D10、D12 | AC-23-1～AC-23-6 | 缺角色变更；TBC-01/02/12；X05、X07、X14 |
| FR-24 公开信息检索响应与易用性（非功能） | US-24 / UC-24 | P0 草稿·TBC-05 | 访客、失主 · 体验 | 候选，BR-24-1～BR-24-4 | 不适用：无性能/易用性分析类，见验证矩阵 | 不适用：性能/易用性无独立业务状态机 | 不适用：UC-24由性能/易用性验证覆盖 | AC-24-1～AC-24-4 | 按质量场景验证；TBC-05/12；X19 |
| FR-25 接入经授权的外部通知渠道 | US-25 / UC-25 | P2 待选型（TBC-04） | 失主、外部消息服务 · 外发 | 预留，BR-25-1～BR-25-4 | E-14 | 不适用：没有Notification投递状态图；S02只是业务事件来源 | D11 | AC-25-1～AC-25-2 | 授权检查位置错误；TBC-04/12；X12 |

## 2. 质量要求

12 条均待验证。除外发仅预留，其余可作设计约束候选。最后一列数字是 TBC 编号。关联 AC 供定位业务场景，具体判据按 SRS §9.2 独立执行。图只能说明验证路径，不能证明质量达标。

| 要求 | 优先级及状态 | 关联需求与场景 | 角色与模块 | 类 E | 状态 | 交互 D | 关联 AC 与验证方法 | 未决 |
|---|---|---|---|---|---|---|---|---|
| NFR-PERF-01 公开信息检索响应 | P0 拟议阈值，待审 | FR-24（检索场景FR-02） · US-24 / UC-24 | 访客与师生/检索 | E-04 | 不适用：无性能状态机 | D02 | AC-24-1～AC-24-4；记录环境；1000条合成公开数据、100次组合检索；成功率 100%，P95 ≤3 秒，抽检 10 条结果正确（拟议） | 05/12 环境 |
| NFR-PERF-02 核心页面可交互时间 | P1 拟议，待审 | FR-24 · US-24 / UC-24 | 访客与师生/页面 | 不适用：质量/过程指标无独立实体模型 | 不适用：页面加载指标无业务状态机 | D01、D02、D03 | AC-24-1～AC-24-4；3页、每页10次，记录设备/校园网及移动网；P75 FCP≤2秒、TTI≤2.5秒 | 05/12 设备 |
| NFR-SEC-01 字段级最小披露 | P0 权限细则待确认 | FR-12 · US-12 / UC-12 | 全角色/披露 | E-02、E-04、E-08 | 不适用：字段隔离为跨状态约束 | D02、D03、D10 | AC-12-1～AC-12-4；公开列表/详情/检索逐字段白名单检查，非公开字段泄露为0；授权者只见范围内字段 | 02 字段 |
| NFR-SEC-02 凭据与敏感数据存储 | P0 5分钟拟议；待审 | FR-12 · US-12 / UC-12 | 全角色/存储 | E-01、E-08、E-17 | 不适用：未建存储安全状态机 | D10 | AC-12-1～AC-12-4；检查口令哈希、敏感字段存储、私有材料、日志脱敏及密钥；下载过期/越权访问失败 | 02/12 时效 |
| NFR-SEC-03 角色权限隔离 | P0 矩阵待确认 | FR-23 · US-23 / UC-23 | 全角色/授权 | E-01、E-02 | 不适用：Role是权限集合，无独立状态图 | D04、D05、D06、D08、D10、D12 | AC-23-1～AC-23-6；访客+三类角色×14功能域，纵向及水平越权全拒；正向授权成功，响应无越权字段 | 01/02 权限 |
| NFR-SEC-04 关键操作审计 | P0 未启用候选操作列不适用 | FR-21（相关FR-10/23） · US-21 / UC-21；相关UC-10/23 | 工作人员及管理员/审计 | E-11、E-17 | S01 T1/T4/T5，审计另核 | D04、D05、D06、D07、D10、D12 | AC-21-1～AC-21-4；核对9类已启用关键操作日志，字段完整率100%，材料访问逐次留痕；D10 失败拒返仅见图注，仍需补图与实际验证；拒绝改删历史 | 02 审计缺口 X07 |
| NFR-PRIV-01 最小必要与告知 | P0 7工作日仅拟议 | FR-12 · US-12 / UC-12 | 全角色/隐私 | E-01、E-04、E-08、E-15 | 不适用：未建个人信息删除状态图 | D01、D03、D10、D13 | AC-12-1～AC-12-4；每收集字段有用途，无禁止号码/口令，说明与删除申请入口可用；响应期限另行评审 | 10 期限 |
| NFR-USE-01 核心任务可自助完成 | P1 拟议，待审 | FR-24 · US-24 / UC-24 | 首次用户/界面 | 不适用：质量/过程指标无独立实体模型 | 不适用：任务用时/步数不是实体状态 | D01、D02、D03 | AC-24-1～AC-24-4；5名首次使用者任务走查；≥4人5分钟完成发布，3步到检索且≥4人区分接收状态 | 12 用户走查 |
| NFR-REL-01 一致性与重复操作防护 | P0 规模拟议；待执行 | FR-11（相关FR-06/10） · US-11 / UC-11；相关UC-06/10 | 工作人员/交付 | E-06、E-10、E-11、E-17 | S01 T4/T7 | D07 | AC-11-1～AC-11-4；2～10并发与重复请求、事务故障注入；仅一次有效交付，状态/交付/经手/审计一致 | 06 阻塞 X08 |
| NFR-MAINT-01 自动化测试与 CI | P0 待工程验证 | 无独立业务FR；CON-01/02/03 · 不适用：课程/过程约束，无独立US/UC | 开发与评审人/CI | 不适用：质量/过程指标无独立实体模型 | 不适用：CI/覆盖率/过程约束无业务状态机 | 不适用：课程/CI过程约束，无业务交互图 | 无独立 AC，按过程证据检查；CI、静态检查、覆盖率报告与合并记录；核心覆盖率60%拟议；保护已开，未配置必需状态检查 | 12 流水线 |
| NFR-COMP-01 浏览器与设备兼容 | P1 目标环境拟议 | FR-24 · US-24 / UC-24 | 用户/跨端 | 不适用：质量/过程指标无独立实体模型 | 不适用：浏览器兼容性无业务状态机 | D01、D02、D03、D13 | AC-24-1～AC-24-4；5类浏览器/设备走查发布、检索、详情、本人管理；记录版本/375px截图与遮挡问题 | 12 设备 |
| NFR-INT-01 外部通知可靠性 | P1 随 P2 待接入授权 | FR-25 · US-25 / UC-25 | 接收人及外部服务/通知 | E-14 | 不适用：Notification状态字段非独立状态机 | D11 | AC-25-1～AC-25-2；获批启用后做401/超时/限流故障注入；失败可查、不改变审核结论、不泄密；10秒/3次重试拟议 | 04/12 仅预留 X12 |

## 3. 反查模型

按上表实际引用汇总，含只读、触发点和测量场景。L 与争议表为文字转换表。D 链接固定到合并提交，未画出的异常分支仍按冲突表跟进。

| 元素 | 需求 |
|---|---|
| E-01 | FR-01、FR-04、FR-16、FR-18、FR-23、NFR-SEC-02、NFR-SEC-03、NFR-PRIV-01 |
| E-02 | FR-02、FR-03、FR-08、FR-10、FR-12、FR-23、NFR-SEC-01、NFR-SEC-03 |
| E-03 | FR-01、FR-16、FR-17、FR-22 |
| E-04 | FR-02、FR-03、FR-04、FR-06、FR-07、FR-12、FR-22、NFR-PERF-01、NFR-SEC-01、NFR-PRIV-01 |
| E-05 | FR-03、FR-05、FR-06、FR-07、FR-08 |
| E-06 | FR-03、FR-06、FR-07、FR-08、FR-10、FR-11、FR-14、FR-15、FR-18、FR-20、FR-21、NFR-REL-01 |
| E-07 | FR-10、FR-11、FR-13、FR-14、FR-15、FR-18、FR-19、FR-20 |
| E-08 | FR-09、FR-10、FR-12、FR-18、FR-19、NFR-SEC-01、NFR-SEC-02、NFR-PRIV-01 |
| E-09 | FR-10、FR-19 |
| E-10 | FR-11、FR-20、NFR-REL-01 |
| E-11 | FR-06、FR-07、FR-11、FR-14、FR-21、NFR-SEC-04、NFR-REL-01 |
| E-12 | FR-11、FR-14、FR-15 |
| E-13 | FR-15 |
| E-14 | FR-06、FR-11、FR-13、FR-14、FR-17、FR-25、NFR-INT-01 |
| E-15 | FR-17、NFR-PRIV-01 |
| E-16 | FR-22 |
| E-17 | FR-01、FR-06、FR-07、FR-10、FR-11、FR-12、FR-14、FR-15、FR-21、FR-22、FR-23、NFR-SEC-02、NFR-SEC-04、NFR-REL-01 |
| S01 | FR-03、FR-06、FR-07、FR-08、FR-11、FR-13、FR-14、FR-15、FR-18、FR-20、FR-21、NFR-SEC-04、NFR-REL-01 |
| S02 | FR-10、FR-13、FR-18、FR-19、FR-20、FR-25 |
| S03 | FR-04、FR-22 |
| LostItemPost | FR-01、FR-16、FR-17、FR-22 |
| ClaimDispute | FR-14、FR-21 |
| [D01](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D01-publish-lost-post.mmd) | FR-01、NFR-PERF-02、NFR-PRIV-01、NFR-USE-01、NFR-COMP-01 |
| [D02](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D02-search-and-custody-status.mmd) | FR-02、FR-03、FR-12、NFR-PERF-01、NFR-PERF-02、NFR-SEC-01、NFR-USE-01、NFR-COMP-01 |
| [D03](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D03-publish-found-and-handover-channel.mmd) | FR-04、FR-05、NFR-PERF-02、NFR-SEC-01、NFR-PRIV-01、NFR-USE-01、NFR-COMP-01 |
| [D04](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D04-receive-confirm-and-receipt.mmd) | FR-06、FR-07、FR-13、FR-21、FR-23、NFR-SEC-03、NFR-SEC-04 |
| [D05](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D05-on-site-register-and-inventory.mmd) | FR-07、FR-08、FR-21、FR-23、NFR-SEC-03、NFR-SEC-04 |
| [D06](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D06-claim-apply-and-review.mmd) | FR-09、FR-10、FR-18、FR-19、FR-20、FR-23、NFR-SEC-03、NFR-SEC-04 |
| [D07](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D07-deliver-and-prevent-duplicate.mmd) | FR-11、FR-13、FR-21、NFR-SEC-04、NFR-REL-01 |
| [D08](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D08-claim-dispute-review.mmd) | FR-13、FR-14、FR-21、FR-23、NFR-SEC-03 |
| [D09](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D09-overdue-disposition.mmd) | FR-15 |
| [D10](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D10-evidence-access-and-field-filter.mmd) | FR-10、FR-12、FR-23、NFR-SEC-01、NFR-SEC-02、NFR-SEC-03、NFR-SEC-04、NFR-PRIV-01 |
| [D11](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D11-notification-and-external-channel.mmd) | FR-13、FR-25、NFR-INT-01 |
| [D12](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D12-report-and-takedown.mmd) | FR-22、FR-23、NFR-SEC-03、NFR-SEC-04 |
| [D13](https://github.com/wwwchangjin/campus-lost-found-system/blob/394b0041f675a269db69cb3a3fdd94cd68084b76/models/sequence-diagrams/D13-lost-post-update-and-tip.mmd) | FR-13、FR-16、FR-17、NFR-PRIV-01、NFR-COMP-01 |

<a id="m1-coverage"></a>

## 4. M1 实现与测试索引（2027-01-01，待复核）

沿用 §1 的 US、UC、AC 和 §2 的质量要求。下表按[迭代计划 §4.3](../process/iteration-plan.md)列出 M1 适用范围，测试编号来自[用例库](../testing/test-cases-v0.1.md)。实现按 [main@c82aa34](https://github.com/wwwchangjin/campus-lost-found-system/commit/c82aa34c8516e027d5e482977fe9a9bca06b1fc1) 核对。公开页面另列 [#140](https://github.com/wwwchangjin/campus-lost-found-system/pull/140) 候选代码。实际执行证据和未通过项见[M1 验收记录](../testing/m1-acceptance.md)。

| 需求与故事 Issue | 实现 PR 和代码入口 | 验收与测试 | 核对边界 |
| --- | --- | --- | --- |
| FR-01 · #19 | [#113](https://github.com/wwwchangjin/campus-lost-found-system/pull/113) · [Publish.vue](../../frontend/src/Publish.vue)、[LostPosts](../../backend/src/main/java/edu/campus/lostfound/posts/LostPosts.java) | M1-T01 · TC-01-01～03、E2E-M1-03 | 必填、遮蔽、真实写入与重启复查 |
| FR-04 · #22 | [#114](https://github.com/wwwchangjin/campus-lost-found-system/pull/114)、[#141](https://github.com/wwwchangjin/campus-lost-found-system/pull/141) · [FoundPosts](../../backend/src/main/java/edu/campus/lostfound/posts/FoundPosts.java)、[FoundAutoPublishTest](../../backend/src/test/java/edu/campus/lostfound/FoundAutoPublishTest.java) | M1-T01、M1-T05 · TC-04-01～02、E2E-M1-03 | 文字按开关公开，带图整帖不公开。演示设置不裁决 TBC-11 |
| FR-02 · #20 | [#104](https://github.com/wwwchangjin/campus-lost-found-system/pull/104)、[#128](https://github.com/wwwchangjin/campus-lost-found-system/pull/128) · [PublicItems](../../backend/src/main/java/edu/campus/lostfound/posts/PublicItems.java)、[PublicSearch](../../backend/src/main/java/edu/campus/lostfound/posts/PublicSearch.java)，#140 的 PublicItems.vue | M1-T02 · TC-02-01～03、IT-SEARCH-01、E2E-M1-02 | 空结果、下架过滤、稳定分页和真实页面待交叉复测 |
| FR-03、FR-09 · #21、#27 | [#138](https://github.com/wwwchangjin/campus-lost-found-system/pull/138) · 操作 5 详情配图，#140 的 [ItemDetail.vue](https://github.com/wwwchangjin/campus-lost-found-system/blob/2338f596218e680549dba18a49c969e64701188d/frontend/src/ItemDetail.vue)、[Guidance.vue](https://github.com/wwwchangjin/campus-lost-found-system/blob/2338f596218e680549dba18a49c969e64701188d/frontend/src/Guidance.vue) | M1-T03 · TC-03-01～05、TC-09-01～02、IT-SEARCH-02 | M1 只核对未接收及公开指引。静态说明未验证操作 7，实际入库数据在 M2 复验 |
| FR-16 · #34 | [#115](https://github.com/wwwchangjin/campus-lost-found-system/pull/115) · [Maintain.vue](../../frontend/src/Maintain.vue)、[LostMaintenance](../../backend/src/main/java/edu/campus/lostfound/posts/LostMaintenance.java) | M1-T04 · TC-16-01～03、IT-CONTRACT-01、E2E-M1-03 | [#106](https://github.com/wwwchangjin/campus-lost-found-system/issues/106) 补录本人列表和状态转换。非本人、旧版本、重开均拒绝 |
| FR-23 · #41 | [#125](https://github.com/wwwchangjin/campus-lost-found-system/pull/125)、[#127](https://github.com/wwwchangjin/campus-lost-found-system/pull/127) · [Security](../../backend/src/main/java/edu/campus/lostfound/identity/Security.java)、Principal | M1-T04、M1-T05 · TC-23-01～06、IT-PERM-01、E2E-M1-01 | NFR-SEC-03。核对会话、撤权及对象归属，未启用角色路径单列 |
| FR-12 · #30 | #128 · [FileController](../../backend/src/main/java/edu/campus/lostfound/identity/FileController.java)、PostImages、PostRules | M1-T05 · TC-12-01～04、IT-SEARCH-02、NFR-TC-03/04/07 | NFR-SEC-01/02、NFR-PRIV-01。核对公开字段及受限图。私有材料完整流程转 M2 验证 |
| FR-24 · #42 | #104、#140 · PublicSearch、ApplicationTest.measuredSearchOnThousandPosts、公开页面 | M1-T06 · TC-24-01～04、NFR-TC-01/02/08/11 | NFR-PERF-01/02、NFR-USE-01、NFR-COMP-01。权限用例 NFR-TC-05 由 T04 复用。性能阈值仍为拟议 |

**反查入口**　[ApplicationTest](../../backend/src/test/java/edu/campus/lostfound/ApplicationTest.java) 覆盖检索、版本、撤权、事务、配图与性能。[posts.spec.ts](../../frontend/e2e/posts.spec.ts) 覆盖发布、移图及本人维护，#140 的 [public-items.spec.ts](https://github.com/wwwchangjin/campus-lost-found-system/blob/2338f596218e680549dba18a49c969e64701188d/frontend/e2e/public-items.spec.ts) 使用模拟响应，需补真实联调。NFR-MAINT-01 由 UT-DB-01、IT-CONTRACT-01 和 CI 记录验证。FR-17 仍依赖范围批准，不因共用 E2E-M1-03 自动纳入。
