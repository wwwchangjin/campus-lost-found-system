# 系统部署设计与网络拓扑

徐千顺 · 第 16 周评审稿 v0.1 · [#120](https://github.com/wwwchangjin/campus-lost-found-system/issues/120) · 供 [#105](https://github.com/wwwchangjin/campus-lost-found-system/issues/105) 联审

依据 [ADR-0001](adr/0001-modular-monolith.md)、[概要架构](architecture-design.md)、[Compose](../../compose.yaml)、[Nginx](../../deploy/nginx.conf) 和[启动脚本](../../scripts/dev.sh)。两幅图分别回答正式环境允许哪些连接、开发机当前能运行哪些节点。部署目标尚待环境和授权确认。

## 1. 正式部署目标

![单服务器生产规划与信任边界](../../models/deployment/system-deployment.svg)

[编辑 D01](../../models/deployment/system-deployment.drawio)

| 源与目标 | 协议、访问边界 | 制品及运行责任 |
|---|---|---|
| 电脑或手机浏览器 → 校园网络入口 → web | TCP 443，HTTPS，防火墙限制到获准网络 | 浏览器运行 Vue。Nginx 提供静态文件，统一转发 API。TLS 证书由部署方提供，禁止使用开发证书。 |
| web → api | 容器内 HTTP 8080，只允许反代访问 | 同源 `/api/` 转发到 Spring Boot，保留 Host 和原始协议。会话 Cookie 设 Secure、HttpOnly、SameSite，写请求校验 CSRF。 |
| api → db | 内网 JDBC 5432，不对客户端映射 | PostgreSQL 17 保存账号、角色、业务记录、文件元数据和审计。迁移凭据与运行凭据分开管理。 |
| api → 私有存储 | 内部 S3 兼容接口 8333，拒绝匿名访问 | SeaweedFS 持有证明原件。应用逐次授权、写访问审计并代理返回。公开图片使用独立持久卷，经 API 复核可见性，不将卷挂到 Nginx。 |
| api → IF-01 | 拟经批准后出站 HTTPS 443 | 端点、证书及真实账号接入待确认。未授权或故障时拒绝建立已认证会话并留审计。IF-02 等候选外联未开放。 |

采用一个应用节点和一个数据库事务边界，可在同一事务内完成角色与审计、交付与经手更新。与分布式拆分相比，课程演示所需的运维和故障定位步骤更少。代价是主机故障会同时中断服务。独立备份用于恢复，不能消除单机停机窗口。后续扩大规模前先测量负载、存储吞吐和会话需求，再决定是否拆出数据服务或增加副本。

## 2. 开发与集成环境

![开发端口映射及分支存储增量](../../models/deployment/development-deployment.svg)

[编辑 D02](../../models/deployment/development-deployment.drawio) · [开发操作说明](../../deploy/README.md)

| 版本依据 | 可检查的差异 | 不应带到正式环境的设置 |
|---|---|---|
| main 5f8de0e、#89 | web 映射 `127.0.0.1:8443 → 443`，db 映射 `127.0.0.1:55432 → 5432`。api 用 10001 运行，未映射宿主端口。容器间用服务名解析，静态目录、证书和 jar 只读挂载。 | 本机数据库调试口、自签名证书、local profile 与测试账号 |
| #125（#87） | 注入独立 DEV_PASSWORD，使用本地账户夹具。浏览器先访问 auth/me 获取 CSRF，未登录应为 401。 | 真实校园认证尚未接入，不能以夹具证明 IF-01 可用 |
| #126、#128 | API 同时加入默认网络与 internal 的 private-storage。evidence-store 只接私网，evidence-init 检查私桶、匿名拒绝、写入和回读后退出。API 等待数据库健康与初始化成功。 | 开发桶、启动探针凭据和合成授权投影 |
| #104、#113、#128 | 新开发库依序迁移 V1、V2、V2.1，local 增加载入重复脚本。公开图片位于 api-tmp 卷的专用目录，证明材料为 dev-evidence，数据库为 dev-db。#115 另有 V3。 | 不对旧夹具库自动 baseline，不将本地临时目录或样例数据作为正式备份 |

**端口边界。** 回环 55432 仅用于本机开发，正式环境不开放数据库端口。默认容器网络提供服务发现，不能仅凭“不映射端口”断言容器之间完全隔离。正式部署需以网络策略限制 web 到数据层，验证非授权容器无法访问数据服务。应用只信任受控入口注入的转发头。

## 3. 启动与故障定位

在独立工作树使用 Bash 和 Docker Compose，先确认 8443、55432 未被占用。每套环境设置独立项目名。数据库、对象和测试账号均用合成数据。

```bash
export COMPOSE_PROJECT_NAME=campus-m1-review
bash scripts/dev.sh init
docker compose --env-file .local/dev.env config --quiet
bash scripts/dev.sh up
docker compose --env-file .local/dev.env ps -a
curl -ks -o /dev/null -w '%{http_code}' https://127.0.0.1:8443/api/v1/auth/me
bash scripts/dev.sh down
```

本地自签名检查才使用 `-k`。CI 已构建 jar 和 dist 时可用 `serve`。查看日志前遮蔽密钥、凭据和真实身份标识。常规停止保留卷。

| 检查点 | 预期结果 | 异常时先检查 |
|---|---|---|
| 页面与 API | 同一来源，刷新前端路由仍返回页面；匿名 me 返回 401 | Nginx 挂载、转发前缀、证书、API 健康 |
| 数据库与迁移 | 版本顺序正确，无失败迁移；旧夹具库拒绝自动接管 | 数据库 URL、目标 schema、Flyway 历史和脚本顺序 |
| 材料隔离 | 宿主无 8333 映射，匿名访问桶被拒；撤权后再次读取无内容 | 内网、桶策略、当前点位、核验关联和审计写入 |
| 审计或身份故障 | 审计失败不得返回原件，身份源故障不得建立已认证会话 | 事务回滚、审计故障码和当前 profile |
| 应用重启 | 重新登录后业务数据可核对，确认响应丢失按原键核实 | 持久卷、账号授权、幂等记录和业务快照 |

## 4. 备份与恢复边界

1. 记录应用提交、迁移版本、数据库备份和对象清单批次。演练先停写或取得等价的一致性点，同时保存私桶和公开图。介质加密并与应用主机分开保管。
2. 在隔离网络按同一批次恢复，先数据库和对象，再应用。校验引用、文件字节数和摘要，检查软删除和未授权访问行为。缺失对象保持拒绝读取，不能回退到公开路径。
3. 验证存在一条交付对应一组成功经手与审计，原键重试不新增交付。核对匿名检索、本人维护和撤权后材料访问。任一完整性检查失败则保留原环境，停止切换。
4. #102 仅提供隔离开发环境成对恢复演练。正式保留期限、RPO、RTO、异地介质与运维责任须经小组确认。演练时间和结果必须引用实际日志。

**联审记录。** 由组长在 #105 记录评审版本、人员、日期、遗留项和签字。开发环境的通过记录与正式环境验收分列。
