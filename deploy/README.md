# 本地开发

在仓库根目录运行。支持 Linux Bash 与 Windows Git Bash（Docker Desktop Linux 容器）。准备 Docker Compose v2、OpenSSL、curl。首次构建需联网下载依赖。开发库只监听 127.0.0.1:55432，网页入口为 https://127.0.0.1:8443。

## Docker 启动

```bash
bash scripts/dev.sh up
```

脚本在容器内执行 Maven 打包和 npm ci、类型检查与构建，再启动 PostgreSQL 17、Java 21 和 Nginx。开发证书仅适用于本机，初次访问需在浏览器核实本地自签证书。用 `bash scripts/dev.sh down` 停止服务并保留数据库卷。重建前先停服务，避免替换运行中挂载的产物。

## IDE 热更新

安装 JDK 21、Maven 3.9、Node 22.12+（22 系列）。先停止 Compose 中的 API 和网页，再运行以下命令。

```bash
bash scripts/dev.sh db
bash scripts/dev.sh api
```

另一个终端执行 `cd frontend && npm ci && npm run dev`，访问 https://127.0.0.1:5173。也可从 IDE 启动 Application，指定 local 配置和 .local/dev.env 中的环境变量。Vite 代理 /api，浏览器不直接访问 8080。

## 检查与联调

```bash
mvn -B -f backend/pom.xml verify
(cd frontend && npm ci && npm test && npm run build && npx playwright install chromium)
bash scripts/dev.sh serve
set -a; source .local/dev.env; set +a
npm --prefix frontend run e2e
bash scripts/dev.sh down
```

serve 复用上一步构建的文件。后端测试经 Testcontainers 创建独立数据库，JaCoCo 报告位于 backend/target/site/jacoco/index.html。浏览器测试默认连接本地 Compose，使用 IDE 时设置 BASE_URL=https://127.0.0.1:5173。仅对自己启动的测试环境执行会写数据的测试。

首次启动会在 .local 下生成数据库密码与证书，不得提交。保留数据库卷时请保留 dev.env。查看服务日志使用 `docker compose --env-file .local/dev.env logs`。local 禁用 Flyway，正式迁移由数据库负责人维护，正式环境不得复用开发库或密钥。

## M1-01 联调

启动后访问首页进入登录。仅 local 配置允许以下合成身份，它们共用本机首次启动随机生成的 DEV_PASSWORD。请从本地 .local/dev.env 读取，不要在聊天、截图、提交或 Issue 中粘贴口令。口令验证使用进程内 BCrypt 摘要，数据库不保存开发口令。

| 账号 | 初始角色 | 页面 |
| --- | --- | --- |
| dev-student | R2 | 我的账户 |
| dev-staff | R3 | 我的账户；本点授权映射待暂存模块接入 |
| dev-admin | R4 | 我的账户、角色管理、审计记录 |

开发数据写入独立的 m1_dev schema。重启保留角色及审计，初始化不会重置角色。演示时可用两个浏览器分别登录管理员和普通账号，在角色管理中调整普通账号权限，输入理由并确认。另一个浏览器刷新后应看到最新角色，管理员在审计记录中可查看变更。不能撤销最后一个有效管理员。登录连续五次错误后锁定 15 分钟，30 分钟空闲需重新登录。

执行浏览器测试前，在仓库根目录的 Bash 会话中执行 `set -a; source .local/dev.env; set +a`。测试需要初始角色，测试会授予再撤销 dev-student 的工作人员角色并留下审计。不要对共享环境运行。开发版本只用于本地联调，不作为正式校园认证或获批演示认证。未启用 local 时不加载合成身份，校园认证未接入将拒绝登录。

### 其他模块如何接入

- 前端使用 src/api.ts 的 request 和 src/session.ts 的 useSession，写操作应先由 GET /api/v1/auth/me 初始化会话与 X-CSRF-TOKEN。退出及重新登录后重新获取令牌。令牌过期时重新加载页面，不自动重放业务写入。
- 后端从 Spring Security 的 @AuthenticationPrincipal 取得当前 Principal。接入新路径时在 Security 中显式声明访问规则，额外用服务端对象的属主和授权点位判断范围。不要直接信任请求携带的用户 ID 或点位权限。
- 正式迁移需要确认授权关系字段、账户状态、审计及认证服务的锁定记录策略。正式数据库不执行 local/accounts.sql。新建的其他业务表请由所属模块与数据库负责人协调，不能把开发夹具当作 Flyway V1。

### #92 私有证明材料（API v1.2）

- 按上文执行 `bash scripts/dev.sh init`、`bash scripts/dev.sh up`。密钥随机写入忽略的 `.local/dev.env`。Compose 在内部网络启动 `chrislusf/seaweedfs:4.17`，初始化 `campus-evidence` 私桶，数据卷 `dev-evidence`，不映射 S3 端口。独立启动 API 须配置 `EVIDENCE_ENDPOINT`、`EVIDENCE_BUCKET`、`EVIDENCE_ACCESS_KEY` 和 `EVIDENCE_SECRET_KEY` 指向预建私桶，否则上传返回 503。
- 用已登录 R2/R3/R4 的会话及新 CSRF 令牌提交 `POST /api/v1/files`，multipart 字段为 `purpose=EVIDENCE` 和单个 `file`（合成 PDF/JPEG/PNG，≤10 MiB，校验 MIME 与文件头）。201 取 `data.fileId`。本人带令牌 `DELETE /api/v1/files/{id}`：未引用 204 软删，已引用 409 `FILE_IN_USE`，他人或已删除 404。`GET /api/v1/files/{id}/content` 仅经[逐次授权及审计的代理](../docs/m2-evidence-access.md)访问。
- 核验模块在同一 PostgreSQL READ COMMITTED 事务中先核实目标与业务权限，再调用 `identity.EvidenceFiles.attach(ownerId, fileId, claimApplicationId, custodyRecordId, type, description)`，返回 `evidenceId`。属主取自服务端，申请与登记只传一个，禁止直接插引用绕过行锁。`local/evidence.sql` 仅为 `m1_dev` 夹具，不创建目标或授权；正式约束待数据库模块接入。`file_object.sha256_hex` 是原始字节的 64 位小写 SHA-256，供 #94/#96 校验。软删不清理原件，保留期及孤儿对象清理另定。
- 验证：Docker 运行时执行 `mvn -f backend/pom.xml -Dtest=EvidenceTest test`。Testcontainers 自建 PostgreSQL 17 和 SeaweedFS，使用随机密钥和端口，不依赖开发库。
