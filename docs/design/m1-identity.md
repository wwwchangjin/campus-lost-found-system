# M1-01 身份与权限构件详细设计

徐千顺 · v0.1 · 评审稿 · [任务 #85](https://github.com/wwwchangjin/campus-lost-found-system/issues/85)

对应[迭代计划 §3～4](../process/iteration-plan.md)、[SRS FR-23](../requirements/srs-v3.0.md)、[接口契约 v1.2](api-design.md) 和[概要规约 HLD-05](overview-design-specification.md)。本轮覆盖账户、授权与审计。其他模块按各自迭代接入数据范围检查。

## 一次请求如何到达业务模块

```mermaid
sequenceDiagram
    participant V as Vue / Pinia
    participant S as 同源入口与 Spring Security
    participant I as 身份服务
    participant D as PostgreSQL
    V->>S: GET /api/v1/auth/me
    S-->>V: 401 或 200，响应头 X-CSRF-TOKEN
    V->>S: POST /api/v1/auth/login，携带令牌
    S->>I: 校验通过后提交凭据
    I->>D: 锁定账号，检查锁定期和凭据，记录结果
    D-->>I: 提交成功
    I-->>V: 更换会话 ID，返回 UserSession
    V->>S: GET /api/v1/auth/me 刷新令牌和身份
    S->>D: 按会话中的账号 ID 读取当前角色
    S-->>V: 200 或 401
```

浏览器仅访问同源 HTTPS。开发时 Vite 代理 API，Compose 使用 Nginx。服务端会话只保留主体标识，30 分钟空闲失效。Cookie 使用 Secure、HttpOnly 和 SameSite。CSRF 令牌在前端内存中保存，所有写操作（含登录、退出）必须携带，缺失或无效返回 403 CSRF_INVALID。身份切换后重新获取令牌，退出销毁会话。不得把口令、会话或令牌写入日志、URL 或本地存储。

## 构件接口与职责

| 调用入口（前缀 /api/v1） | 输入与结果 | 约束 |
| --- | --- | --- |
| #1 POST /auth/login | identity、credential → UserSession，displayName 必返可空 | 认证失败统一 401 AUTH_INVALID。第 5 次失败落锁并写审计，15 分钟内再试返回 429。成功清零。 |
| #2 POST /auth/logout | 当前会话 → 204 | 已注销的会话不能再访问受保护资源。 |
| #3 GET /auth/me | 当前会话 → UserSession | 游客返回 401 AUTH_REQUIRED。登录前可据响应头初始化 CSRF。 |
| #38 GET /admin/users | keyword、page、pageSize → 分页脱敏账号 | 仅 R4。按显示名或身份标识检索，禁止返回完整校园标识和凭据。 |
| #39 PUT /admin/users/{id}/roles | 非空角色集合、reason → userId、roles | 仅 R4。前端确认后提交，服务端复核，禁止撤销最后一个有效管理员。 |
| #40 GET /admin/audit-logs | action、targetType、actor、from、to、分页 → 只读审计页 | 仅 R4。角色变更含操作者、目标、前后值、理由和时间。 |

- 前端公共请求封装处理统一响应、204、错误和追踪标识。路由守卫只负责导航，页面隐藏按钮不授予权限。其他成员从同一会话状态读取当前用户。
- 后端位于 `edu.campus.lostfound`。按身份、发布、暂存、文件、治理、通知划分包，业务模块按需创建。身份模块提供当前用户 ID、角色以及本人和本点判断。R1 代表匿名访问，R2、R3、R4 按显式授权判定，管理员不自动拥有现场交付权。
- 本人范围由服务端比较登录主体和业务对象属主。本点权限要求 R3 且目标点位属于权威授权集合，缺失映射时拒绝。授权集合由后续点位模块提供，不使用客户端自报范围。新接口默认拒绝，接入时补充路由规则及对象校验测试。
- 角色更新在单一事务中串行复核操作者、目标及剩余有效管理员数量，替换关联并追加审计。最后管理员冲突返回 409 LAST_ADMIN，审计失败返回 503 AUDIT_FAILED 并回滚。下一次请求重新读取授权，旧会话不得缓存旧角色。登录失败计数、锁定和锁定审计一起提交，再返回认证错误。

## 运行边界与协作

- `backend/` 使用 Java 21、Maven、Spring Boot 4.2.1、Spring Security、JDBC、Flyway、springdoc 3.3.1。数据库为 PostgreSQL 17。`frontend/` 使用 Vue 3、TypeScript、Vite、Pinia 和 Element Plus，精确依赖由锁文件记录。Compose、Nginx 和脚本提供同源启动，SeaweedFS 随 M2 接入。
- 本地开发和隔离测试使用合成账号，校验散列口令并返回 PASSWORD。正式环境不加载夹具。IF-01 未接入或不可用时返回 503 DEPENDENCY_UNAVAILABLE，记故障且不建立已认证会话。禁止自动启用演示账号。白名单演示和真实身份接入均须另行授权。
- 账户、角色、关联、审计表对齐 [ER](er-design.md) 与 [#84](https://github.com/wwwchangjin/campus-lost-found-system/pull/84) 的候选字段。开发凭据和失败计数仅存隔离环境。宋新悦负责正式 Flyway V1，接入时用空库迁移后复跑测试，不能对夹具库执行正式迁移。正式认证方的失败计数、点位映射与状态枚举须联审。
- 王长今协调身份源和验收范围，徐千顺提供开发环境、接口和自测，孟圣雨补充独立授权验收。API 变更先与契约负责人核对。尚未实现的库存、审核等业务接口需在接入时补全权限矩阵。

## 验收与证据

| 对应条目 | 验证方法 |
| --- | --- |
| AC-23-1/2 | 匿名访问受保护资源得 401，普通用户访问管理员资源得 403，无目标数据。校验缺 CSRF、越点及非本人拒绝。 |
| AC-23-3/4 | 两个会话验证授撤后下一请求生效，核对审计。并发撤销时至少保留一名有效管理员，审计异常不改变角色。 |
| AC-23-5/6 | 连续五次错误后第六次拒绝，核对锁定记录及到期恢复。未接入校园认证时不建立有效登录。 |
| 工程交付 | GitHub Actions 构建、类型检查、单元与 PostgreSQL 集成测试、浏览器走查。JaCoCo 以核心行覆盖率 60% 为初始目标，记录实际值。 |

本表为验收方案。通过开发测试不代表校园联调、其他模块权限矩阵和 M1 发布已完成。
